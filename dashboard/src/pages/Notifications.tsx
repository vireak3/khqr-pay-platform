import { useState } from "react";
import { api, Delivery, money } from "../api";
import { usePolling } from "../usePolling";

const PILL: Record<Delivery["outcome"], string> = {
  DELIVERED: "paid",
  RETRY_SCHEDULED: "pending",
  PARKED: "expired",
  SKIPPED: "",
};

export default function Notifications() {
  const [rows, setRows] = useState<Delivery[]>([]);
  const [parked, setParked] = useState(0);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  usePolling(async () => {
    try {
      const [d, p] = await Promise.all([api.deliveries(), api.parkingLot()]);
      setRows(d);
      setParked(p.messages);
      setError(null);
    } catch (e) {
      setError((e as Error).message);
    }
  }, 2000);

  async function replay() {
    try {
      const r = await api.replayParkingLot();
      setMessage(`Replayed ${r.replayed} message(s) for a fresh set of attempts.`);
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <div className="stack">
      <section className="card">
        <div className="toolbar">
          <h2>Merchant webhooks</h2>
          <div className={parked ? "parking bad" : "parking"}>
            Parking lot: <b>{parked}</b>
            <button className="secondary" disabled={!parked} onClick={replay}>
              Replay
            </button>
          </div>
        </div>
        <p className="muted">
          Each payment is pushed to the merchant's webhook, signed with HMAC-SHA256. A failed attempt is rejected into
          a wait queue (5 s TTL) and dead-lettered back for another try; after 4 attempts it is parked for an
          operator to replay.
        </p>
        {message && <p className="ok">{message}</p>}
        {error && <p className="error">{error}</p>}
        <table>
          <thead>
            <tr>
              <th>Time</th>
              <th>Merchant</th>
              <th>Bank ref</th>
              <th className="num">Amount</th>
              <th className="num">Attempt</th>
              <th>Outcome</th>
              <th>HTTP</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((r, i) => (
              <tr key={r.eventId + r.attempt + i}>
                <td>{new Date(r.at).toLocaleTimeString()}</td>
                <td>{r.merchantId}</td>
                <td className="mono">{r.transactionRef}</td>
                <td className="num">{money(r.amount, r.currency)}</td>
                <td className="num">{r.attempt}</td>
                <td>
                  <span className={`pill ${PILL[r.outcome]}`}>{r.outcome.replace("_", " ")}</span>
                </td>
                <td className="mono">{r.httpStatus ?? "-"}</td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={7} className="muted center">
                  No deliveries yet. Pay a QR on the Checkout tab.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </section>
    </div>
  );
}
