# KHQR Pay Platform

[![Tests](https://github.com/vireak3/khqr-pay-platform/actions/workflows/tests.yml/badge.svg)](https://github.com/vireak3/khqr-pay-platform/actions/workflows/tests.yml)

A small but complete **KHQR payment platform**: a merchant creates a dynamic KHQR, the customer pays it from any Bakong-connected banking app, the bank confirms it with a signed callback, and the platform then:

- records the payment in a ledger,
- notifies the merchant's backend by webhook, retrying when it fails,
- reconciles the day's payments against the bank's settlement statement every night,
- works out each merchant's payout after fees.

It is built as Spring Boot microservices behind a Spring Cloud Gateway, with a React merchant dashboard, and it all starts with one `docker compose up`.

> The KHQR payload follows the public EMVCo / KHQR layout (TLV tags, CRC16, MD5 as the QR id). The Bakong side is **simulated** (a sandbox endpoint sends the same signed callback a bank would). Nothing here connects to the real Bakong network.

![Checkout: a KHQR waiting for payment, with its payload decoded](docs/1-checkout.png)

| Settlement reconciliation | Webhook retries |
|---|---|
| ![Settlement](docs/3-settlement.png) | ![Webhooks](docs/4-webhooks.png) |

## Architecture

```mermaid
flowchart LR
    UI[React dashboard] --> GW[API Gateway<br/>Spring Cloud Gateway<br/>Redis rate limit]
    POS[POS / merchant app] --> GW
    BANK[Bank / Bakong<br/>signed callback] --> GW
    GW --> PAY[payment-service<br/>WebFlux + R2DBC]
    GW --> SET[settlement-service<br/>Spring MVC + JPA]
    GW --> NOT[notification-service<br/>Spring MVC]
    PAY --> PG1[(payment_db)]
    PAY --> R[(Redis<br/>status cache,<br/>idempotency keys)]
    PAY -- payment.completed --> MQ{{RabbitMQ<br/>topic: payments}}
    MQ --> SET
    MQ --> NOT
    SET --> PG2[(settlement_db)]
    NOT -- HMAC-signed webhook --> MER[Merchant backends]
    CFG[Config Server] -.config.-> GW & PAY & SET & NOT
    PROM[Prometheus] -.scrape.-> GW & PAY & SET & NOT
```

| Service | Port | Stack | Job |
|---|---|---|---|
| `gateway` | 8080 | Spring Cloud Gateway, Redis | Routing, request ids, per-merchant rate limiting |
| `config-server` | 8888 | Spring Cloud Config (native) | Central config for every service |
| `payment-service` | 8081 | **WebFlux + R2DBC**, Redis, RabbitMQ | Build KHQR, status, bank callbacks, QR expiry, event outbox |
| `settlement-service` | 8082 | **Spring MVC + JPA**, RabbitMQ | Ledger, bank statement import, reconciliation batch, payouts |
| `notification-service` | 8083 | Spring MVC, RabbitMQ | Signed merchant webhooks, delayed retry, parking lot |
| `common` | – | plain Java | KHQR builder/parser, CRC16, HMAC signer, event contracts |
| `dashboard` | 3000 | React + TypeScript + Vite | Checkout, transactions, settlement, webhooks |

Infrastructure: PostgreSQL 16 (one database per service), Redis 7, RabbitMQ 3.13, Prometheus.

## Run it

You need Docker Desktop.

```powershell
docker compose up -d --build
```

The first build takes a few minutes. Then open:

- Dashboard: http://localhost:3000
- RabbitMQ management: http://localhost:15672 (user `khqr`, password `khqr`)
- Prometheus: http://localhost:9090 (try `khqr_payments_created_total`)

Check the whole flow end to end:

```powershell
.\scripts\smoke-test.ps1
```

Stop everything (add `-v` to wipe the databases):

```powershell
docker compose down
```

### Development without Docker for the apps

Start only the infrastructure with `docker compose up -d postgres redis rabbitmq`, then run `config-server` first and the other services from your IDE (all defaults point at `localhost`). For the dashboard, `cd dashboard`, `npm install`, `npm run dev`, then open http://localhost:5173 (it proxies `/api` to the gateway).

## Demo walkthrough

1. **Checkout:** pick a merchant and an amount, press **Generate KHQR**. You see the KHQR card, a countdown to expiry, and the decoded payload tag by tag.
2. Press **Simulate customer payment**. The sandbox signs a bank callback; the QR flips to **Paid** within about 1.5 s, because the page polls the status endpoint (served from Redis) the way a POS would.
3. **Webhooks:** M-1001 and M-1002 are delivered on the first try. Pay a QR for **M-1003 (flaky)** and watch two `RETRY SCHEDULED` rows 5 s apart, then `DELIVERED`. Pay one for **M-1004 (down)**: after 4 attempts it is **parked**. Press **Replay** to send it again.
4. **Settlement:** press **Generate sandbox statement** (a bank file built from the ledger, with a wrong amount, a missing payment and an unknown extra payment injected), then **Run reconciliation**. You get matched/discrepancy counts, every line's result, and net payouts per merchant after the 0.4 % fee.

## Design notes

**KHQR payload (`common`).** `KhqrBuilder` writes the EMVCo TLV tags (00, 01, 30 merchant account with the Bakong id, 52, 53, 54, 58, 59, 60, 62 bill/terminal, 99 created/expiry timestamps) and appends the CRC-16/CCITT-FALSE in tag 63. `KhqrParser` checks the CRC and decodes it again. KHR amounts are whole riel, USD has two decimals. The MD5 of the payload is the QR's id, the same way Bakong looks up transactions.

**Reactive payment service.** The QR, status and callback paths are non-blocking end to end (WebFlux, R2DBC Postgres, reactive Redis). RabbitMQ's client is blocking, so publishing runs on `boundedElastic`, off the event loop.

**Safe callbacks.**
- Callbacks are HMAC-SHA256 signed over the raw body and compared in constant time.
- The amount and currency must match the QR, and payment after expiry is rejected (it would need a refund).
- An optimistic-lock `@Version` makes sure two racing callbacks can't both mark a QR paid.
- The same transaction twice gets `DUPLICATE` (banks retry callbacks); a different transaction for an already-paid QR gets `409`.

**Idempotent QR creation.** `Idempotency-Key` is reserved in Redis with `SET NX`, so a POS that retries after a timeout gets the same QR back instead of a second one.

**Status cache.** POS terminals poll status. Pending QRs are cached for 2 s and final ones (paid or expired) for 30 min, and the cache is evicted on payment. If Redis has a problem, requests fall back to the database instead of failing.

**No lost events (outbox).** `payment.completed` is published with publisher confirms. Only after the broker confirms does the payment get `event_published = true`. A relay job re-publishes paid payments whose event was never confirmed, so a broker outage delays events but never loses them. Consumers de-duplicate by transaction reference.

**Two failure strategies on RabbitMQ.**
- **settlement:** listener retries (3 attempts, exponential back-off), then the message is dead-lettered to `settlement.payment-completed.dlq`.
- **notification:** delayed retry without a plugin: a failed delivery is rejected into `notification.wait` (TTL 5 s), dead-lettered back by a dedicated routing key (so settlement doesn't see it again), and counted through `x-death`. After 4 attempts it goes to `notification.parking-lot`, which can be replayed from the API.

**Settlement batch.** A nightly `@Scheduled` job (01:30 Asia/Phnom_Penh) reconciles the previous business day. It reads the ledger in pages of 500 and writes report items with JDBC batching. The reconciliation itself (`ReconciliationEngine`) is a pure function with unit tests. It sorts every transaction into matched, amount mismatch, missing in bank, missing in ledger or duplicate in bank, and only matched payments are paid out. Re-running a day replaces its report.

**Observability.** Every service exposes `/actuator/prometheus`, with business metrics such as `khqr.payments.created`, `khqr.payments.completed`, `khqr.callbacks.rejected{reason}`, `notification.webhooks{outcome}` and `settlement.discrepancies`. The gateway adds an `X-Request-Id` to every request and logs one access line per request.

## API (through the gateway, port 8080)

| Method | Path | |
|---|---|---|
| GET | `/api/merchants` | Seeded demo merchants |
| POST | `/api/payments/qr` | Create a dynamic KHQR (`Idempotency-Key` header optional) |
| GET | `/api/payments?merchantId=&status=` | Latest 50 payments |
| GET | `/api/payments/{id}` | One payment |
| GET | `/api/payments/qr/{md5}/status` | Cached status for polling |
| POST | `/api/payments/callback` | Bank callback, header `X-Bakong-Signature` |
| POST | `/api/sandbox/pay/{md5}` | Sandbox: simulate the bank paying a QR |
| GET | `/api/settlements/days/{date}` | Ledger and statement counts for a day |
| GET | `/api/settlements/ledger?date=` | Ledger entries |
| POST | `/api/settlements/statements/{date}` | Import a bank statement (`text/csv`: `transaction_ref,merchant_id,amount,currency`) |
| POST | `/api/settlements/sandbox/statements/{date}` | Sandbox: generate a statement with discrepancies |
| POST | `/api/settlements/reports/{date}/run` | Run reconciliation now |
| GET | `/api/settlements/reports/{date}` | Report with items and payouts |
| GET | `/api/notifications/deliveries` | Recent webhook attempts |
| GET | `/api/notifications/parking-lot` | Parked message count |
| POST | `/api/notifications/parking-lot/replay` | Replay parked webhooks |

Example:

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/payments/qr -ContentType application/json `
  -Body '{"merchantId":"M-1001","amount":2.50,"currency":"USD"}'
```

## Tests

```powershell
mvn test
```

The unit tests cover:
- the KHQR builder and parser: the CRC check value, a round trip, tampering, riel decimals and input validation
- HMAC signing
- the callback rules: accepted, duplicate, already paid, bad signature, amount mismatch, expired
- the reconciliation engine: every outcome, fees and rounding per currency
- the `x-death` attempt counting

`scripts/smoke-test.ps1` checks the running system end to end.

## What a production version would add

- The passwords and keys in this repository are demo values, and every port is open to your own machine only.
- Real Bakong API integration (token handling, `check_transaction_by_md5` as a fallback when a callback never arrives) and mTLS with the bank.
- Merchant authentication at the gateway (API keys or OAuth2 client credentials) instead of the open demo API.
- Flyway migrations instead of `schema.sql` / `ddl-auto`, and Testcontainers integration tests.
- Secrets from a vault instead of config, and Kubernetes manifests (health probes are already exposed).
- Refund flow for payments that arrive after a QR has expired.
