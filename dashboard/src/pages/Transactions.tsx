import { useState } from "react";
import { api, money, Payment } from "../api";
import { usePolling } from "../usePolling";

export default function Transactions() {
  const [rows, setRows] = useState<Payment[]>([]);
  const [merchantId, setMerchantId] = useState("");
  const [status, setStatus] = useState("");
  const [error, setError] = useState<string | null>(null);

  usePolling(async () => {
    try {
      setRows(await api.payments(merchantId, status));
      setError(null);
    } catch (e) {
      setError((e as Error).message);
    }
  }, 3000);

  return (
    <section className="card">
      <div className="toolbar">
        <h2>Transactions</h2>
        <select value={merchantId} onChange={(e) => setMerchantId(e.target.value)}>
          <option value="">All merchants</option>
          {["M-1001", "M-1002", "M-1003", "M-1004"].map((m) => (
            <option key={m}>{m}</option>
          ))}
        </select>
        <select value={status} onChange={(e) => setStatus(e.target.value)}>
          <option value="">All statuses</option>
          <option>PENDING</option>
          <option>PAID</option>
          <option>EXPIRED</option>
        </select>
      </div>
      {error && <p className="error">{error}</p>}
      <table>
        <thead>
          <tr>
            <th>Created</th>
            <th>Merchant</th>
            <th>Bill</th>
            <th className="num">Amount</th>
            <th>Status</th>
            <th>Bank ref</th>
            <th>Payer</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((p) => (
            <tr key={p.id}>
              <td>{new Date(p.createdAt).toLocaleTimeString()}</td>
              <td>{p.merchantId}</td>
              <td className="mono">{p.billNumber}</td>
              <td className="num">{money(p.amount, p.currency)}</td>
              <td>
                <span className={`pill ${p.status.toLowerCase()}`}>{p.status}</span>
              </td>
              <td className="mono">{p.transactionRef ?? "-"}</td>
              <td className="mono">{p.payerAccount ?? "-"}</td>
            </tr>
          ))}
          {rows.length === 0 && (
            <tr>
              <td colSpan={7} className="muted center">
                No payments yet.
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </section>
  );
}
