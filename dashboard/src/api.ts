export type PaymentStatus = "PENDING" | "PAID" | "EXPIRED";

export interface Merchant {
  id: string;
  name: string;
  bakongAccountId: string;
  city: string;
}

export interface Payment {
  id: string;
  merchantId: string;
  md5: string;
  qrString: string;
  amount: number;
  currency: "KHR" | "USD";
  billNumber: string;
  status: PaymentStatus;
  transactionRef: string | null;
  payerAccount: string | null;
  createdAt: string;
  expiresAt: string;
  paidAt: string | null;
}

export interface StatusView {
  md5: string;
  status: PaymentStatus;
  transactionRef: string | null;
  expiresAt: string;
  paidAt: string | null;
}

export type Outcome = "MATCHED" | "AMOUNT_MISMATCH" | "MISSING_IN_BANK" | "MISSING_IN_LEDGER" | "DUPLICATE_IN_BANK";

export interface Report {
  businessDate: string;
  createdAt: string;
  ledgerCount: number;
  statementCount: number;
  matchedCount: number;
  discrepancyCount: number;
  durationMs: number;
  items: {
    transactionRef: string;
    merchantId: string;
    currency: string;
    ledgerAmount: number | null;
    bankAmount: number | null;
    outcome: Outcome;
  }[];
  payouts: {
    merchantId: string;
    currency: string;
    txCount: number;
    grossAmount: number;
    feeAmount: number;
    netAmount: number;
  }[];
}

export interface Delivery {
  at: string;
  eventId: string;
  merchantId: string;
  transactionRef: string;
  amount: number;
  currency: string;
  attempt: number;
  outcome: "DELIVERED" | "RETRY_SCHEDULED" | "PARKED" | "SKIPPED";
  httpStatus: number | null;
  detail: string | null;
}

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, init);
  const text = await res.text();
  const body = text ? JSON.parse(text) : null;
  if (!res.ok) {
    throw new ApiError(res.status, body?.detail ?? body?.message ?? `HTTP ${res.status}`);
  }
  return body as T;
}

const json = (method: string, body?: unknown, headers: Record<string, string> = {}): RequestInit => ({
  method,
  headers: { "Content-Type": "application/json", ...headers },
  body: body === undefined ? undefined : JSON.stringify(body),
});

export const api = {
  merchants: () => request<Merchant[]>("/api/merchants"),
  createQr: (body: { merchantId: string; amount: number; currency: string; billNumber?: string }) =>
    request<Payment>(
      "/api/payments/qr",
      json("POST", body, { "Idempotency-Key": idempotencyKey(), "X-Merchant-Id": body.merchantId }),
    ),
  status: (md5: string) => request<StatusView>(`/api/payments/qr/${md5}/status`),
  payments: (merchantId?: string, status?: string) => {
    const q = new URLSearchParams();
    if (merchantId) q.set("merchantId", merchantId);
    if (status) q.set("status", status);
    return request<Payment[]>(`/api/payments?${q}`);
  },
  simulatePay: (md5: string) => request<{ result: string }>(`/api/sandbox/pay/${md5}`, json("POST")),
  day: (date: string) =>
    request<{ businessDate: string; ledgerCount: number; statementCount: number }>(`/api/settlements/days/${date}`),
  sandboxStatement: (date: string) =>
    request<{ imported: number }>(`/api/settlements/sandbox/statements/${date}`, json("POST")),
  runSettlement: (date: string) => request<Report>(`/api/settlements/reports/${date}/run`, json("POST")),
  report: (date: string) => request<Report>(`/api/settlements/reports/${date}`),
  deliveries: () => request<Delivery[]>("/api/notifications/deliveries"),
  parkingLot: () => request<{ messages: number }>("/api/notifications/parking-lot"),
  replayParkingLot: () => request<{ replayed: number }>("/api/notifications/parking-lot/replay", json("POST")),
};

/** crypto.randomUUID only exists on secure origins (https or localhost). */
function idempotencyKey(): string {
  if (typeof crypto !== "undefined" && "randomUUID" in crypto) return crypto.randomUUID();
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`;
}

export function money(amount: number | null | undefined, currency: string): string {
  if (amount === null || amount === undefined) return "-";
  return currency === "KHR"
    ? `៛${Math.round(amount).toLocaleString("en-US")}`
    : `$${amount.toLocaleString("en-US", { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

/** Today's business date in Phnom Penh (UTC+7), as YYYY-MM-DD. */
export function phnomPenhToday(): string {
  return new Date(Date.now() + 7 * 3600_000).toISOString().slice(0, 10);
}

/** Splits a KHQR (EMVCo TLV) string into its tags, for display. */
export function parseTlv(data: string): { tag: string; value: string }[] {
  const out: { tag: string; value: string }[] = [];
  let i = 0;
  while (i + 4 <= data.length) {
    const tag = data.slice(i, i + 2);
    const len = parseInt(data.slice(i + 2, i + 4), 10);
    if (Number.isNaN(len)) break;
    out.push({ tag, value: data.slice(i + 4, i + 4 + len) });
    i += 4 + len;
  }
  return out;
}
