import { FormEvent, useEffect, useState } from "react";
import { QRCodeSVG } from "qrcode.react";
import { api, Merchant, money, parseTlv, Payment, PaymentStatus } from "../api";
import { usePolling } from "../usePolling";

const TAG_NAMES: Record<string, string> = {
  "00": "Payload format",
  "01": "Initiation (11 static / 12 dynamic)",
  "30": "Merchant account (Bakong)",
  "52": "Merchant category code",
  "53": "Currency (116 KHR / 840 USD)",
  "54": "Amount",
  "58": "Country",
  "59": "Merchant name",
  "60": "Merchant city",
  "62": "Additional data (bill, terminal)",
  "99": "Timestamps (created / expires)",
  "63": "CRC16",
};

export default function Checkout() {
  const [merchants, setMerchants] = useState<Merchant[]>([]);
  const [merchantId, setMerchantId] = useState("");
  const [amount, setAmount] = useState("2.50");
  const [currency, setCurrency] = useState<"USD" | "KHR">("USD");
  const [payment, setPayment] = useState<Payment | null>(null);
  const [status, setStatus] = useState<PaymentStatus | null>(null);
  const [txRef, setTxRef] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [now, setNow] = useState(Date.now());

  useEffect(() => {
    api.merchants().then((m) => {
      setMerchants(m);
      if (m.length) setMerchantId(m[0].id);
    }, (e) => setError(e.message));
  }, []);

  // Poll status like a POS terminal would, until the QR is paid or expired.
  usePolling(async () => {
    if (!payment) return;
    try {
      const s = await api.status(payment.md5);
      setStatus(s.status);
      setTxRef(s.transactionRef);
    } catch {
      /* keep polling */
    }
  }, 1500, !!payment && status !== "PAID" && status !== "EXPIRED");

  usePolling(() => setNow(Date.now()), 1000, !!payment && status === "PENDING");

  async function create(e: FormEvent) {
    e.preventDefault();
    setError(null);
    setBusy(true);
    try {
      const p = await api.createQr({ merchantId, amount: Number(amount), currency });
      setPayment(p);
      setStatus(p.status);
      setTxRef(null);
    } catch (err) {
      setError((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  async function simulatePay() {
    if (!payment) return;
    setError(null);
    try {
      await api.simulatePay(payment.md5);
    } catch (err) {
      setError((err as Error).message);
    }
  }

  const merchant = merchants.find((m) => m.id === payment?.merchantId);
  const secondsLeft = payment ? Math.max(0, Math.round((Date.parse(payment.expiresAt) - now) / 1000)) : 0;

  return (
    <div className="grid two">
      <section className="card">
        <h2>New KHQR payment</h2>
        <p className="muted">Creates a dynamic KHQR through the gateway, the way a POS terminal would.</p>
        <form onSubmit={create} className="form">
          <label>
            Merchant
            <select value={merchantId} onChange={(e) => setMerchantId(e.target.value)}>
              {merchants.map((m) => (
                <option key={m.id} value={m.id}>
                  {m.name} ({m.id})
                </option>
              ))}
            </select>
          </label>
          <div className="row">
            <label className="grow">
              Amount
              <input value={amount} onChange={(e) => setAmount(e.target.value)} inputMode="decimal" required />
            </label>
            <label>
              Currency
              <select
                value={currency}
                onChange={(e) => {
                  const c = e.target.value as "USD" | "KHR";
                  setCurrency(c);
                  setAmount(c === "KHR" ? "10000" : "2.50");
                }}
              >
                <option>USD</option>
                <option>KHR</option>
              </select>
            </label>
          </div>
          <button className="primary" disabled={busy || !merchantId}>
            {busy ? "Creating..." : "Generate KHQR"}
          </button>
        </form>
        {error && <p className="error">{error}</p>}
        <p className="hint">
          Merchant M-1003 has a flaky webhook (fails twice, then succeeds) and M-1004's webhook is down, so its
          notifications end up in the parking lot. Watch the Webhooks tab after paying.
        </p>
      </section>

      {payment ? (
        <section className="card center">
          <div className={`khqr-card ${status?.toLowerCase()}`}>
            <div className="khqr-head">KHQR</div>
            <div className="khqr-body">
              <div className="khqr-merchant">{merchant?.name ?? payment.merchantId}</div>
              <div className="khqr-amount">{money(payment.amount, payment.currency)}</div>
              <div className="khqr-dash" />
              <div className="khqr-qr">
                <QRCodeSVG value={payment.qrString} size={210} level="M" />
                {status === "PAID" && <div className="overlay paid">✓ Paid</div>}
                {status === "EXPIRED" && <div className="overlay expired">Expired</div>}
              </div>
            </div>
          </div>
          <div className="status-line">
            <span className={`pill ${status?.toLowerCase()}`}>{status}</span>
            {status === "PENDING" && <span className="muted">expires in {secondsLeft}s</span>}
            {txRef && <span className="mono">{txRef}</span>}
          </div>
          {status === "PENDING" && (
            <button className="primary" onClick={simulatePay}>
              Simulate customer payment
            </button>
          )}
          <p className="muted small">
            Simulates the bank: sends an HMAC-signed callback for this QR's md5{" "}
            <span className="mono">{payment.md5.slice(0, 12)}…</span>
          </p>
        </section>
      ) : (
        <section className="card center muted">Generate a QR to see it here.</section>
      )}

      {payment && (
        <section className="card span-2">
          <h3>Decoded payload</h3>
          <p className="mono wrap small">{payment.qrString}</p>
          <table>
            <thead>
              <tr>
                <th>Tag</th>
                <th>Meaning</th>
                <th>Value</th>
              </tr>
            </thead>
            <tbody>
              {parseTlv(payment.qrString).map((t) => (
                <tr key={t.tag}>
                  <td className="mono">{t.tag}</td>
                  <td>{TAG_NAMES[t.tag] ?? ""}</td>
                  <td className="mono wrap">
                    {["30", "62", "99"].includes(t.tag)
                      ? parseTlv(t.value).map((s) => `${s.tag}=${s.value}`).join("  ")
                      : t.value}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}
    </div>
  );
}
