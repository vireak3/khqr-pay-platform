import { useCallback, useEffect, useState } from "react";
import { api, ApiError, money, Outcome, phnomPenhToday, Report } from "../api";

const OUTCOME_LABEL: Record<Outcome, string> = {
  MATCHED: "Matched",
  AMOUNT_MISMATCH: "Amount mismatch",
  MISSING_IN_BANK: "Missing in bank",
  MISSING_IN_LEDGER: "Missing in ledger",
  DUPLICATE_IN_BANK: "Duplicate in bank",
};

export default function Settlement() {
  const [date, setDate] = useState(phnomPenhToday());
  const [counts, setCounts] = useState<{ ledgerCount: number; statementCount: number } | null>(null);
  const [report, setReport] = useState<Report | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setError(null);
    try {
      setCounts(await api.day(date));
      setReport(await api.report(date));
    } catch (e) {
      if (e instanceof ApiError && e.status === 404) setReport(null);
      else setError((e as Error).message);
    }
  }, [date]);

  useEffect(() => {
    void load();
  }, [load]);

  async function step(fn: () => Promise<string>) {
    setError(null);
    setMessage(null);
    try {
      setMessage(await fn());
      await load();
    } catch (e) {
      setError((e as Error).message);
    }
  }

  return (
    <div className="stack">
      <section className="card">
        <div className="toolbar">
          <h2>Settlement reconciliation</h2>
          <input type="date" value={date} onChange={(e) => setDate(e.target.value)} />
        </div>
        <p className="muted">
          The ledger is filled from <span className="mono">payment.completed</span> events. Reconciliation compares it
          with the bank's settlement statement for the day and pays out matched payments minus a 0.4% fee. The
          nightly job does this automatically at 01:30 Phnom Penh time for the previous day.
        </p>
        <div className="steps">
          <div className="step">
            <div className="step-num">1</div>
            <div>
              <b>{counts?.ledgerCount ?? "-"}</b> payments in our ledger
            </div>
          </div>
          <div className="step">
            <div className="step-num">2</div>
            <div>
              <b>{counts?.statementCount ?? "-"}</b> lines in the bank statement
              <button
                className="secondary"
                onClick={() =>
                  step(async () => {
                    const r = await api.sandboxStatement(date);
                    return `Generated a sandbox bank statement with ${r.imported} lines (with a few injected problems).`;
                  })
                }
              >
                Generate sandbox statement
              </button>
            </div>
          </div>
          <div className="step">
            <div className="step-num">3</div>
            <div>
              <button
                className="primary"
                onClick={() =>
                  step(async () => {
                    const r = await api.runSettlement(date);
                    return `Reconciled in ${r.durationMs} ms.`;
                  })
                }
              >
                Run reconciliation
              </button>
            </div>
          </div>
        </div>
        {message && <p className="ok">{message}</p>}
        {error && <p className="error">{error}</p>}
      </section>

      {report && (
        <>
          <section className="stats">
            <div className="stat">
              <div className="stat-value">{report.ledgerCount}</div>
              <div className="stat-label">Ledger</div>
            </div>
            <div className="stat">
              <div className="stat-value">{report.statementCount}</div>
              <div className="stat-label">Bank statement</div>
            </div>
            <div className="stat good">
              <div className="stat-value">{report.matchedCount}</div>
              <div className="stat-label">Matched</div>
            </div>
            <div className={report.discrepancyCount ? "stat bad" : "stat"}>
              <div className="stat-value">{report.discrepancyCount}</div>
              <div className="stat-label">Discrepancies</div>
            </div>
          </section>

          <section className="card">
            <h3>Merchant payouts</h3>
            <table>
              <thead>
                <tr>
                  <th>Merchant</th>
                  <th className="num">Payments</th>
                  <th className="num">Gross</th>
                  <th className="num">Fee</th>
                  <th className="num">Net payout</th>
                </tr>
              </thead>
              <tbody>
                {report.payouts.map((p) => (
                  <tr key={p.merchantId + p.currency}>
                    <td>{p.merchantId}</td>
                    <td className="num">{p.txCount}</td>
                    <td className="num">{money(p.grossAmount, p.currency)}</td>
                    <td className="num">{money(p.feeAmount, p.currency)}</td>
                    <td className="num">
                      <b>{money(p.netAmount, p.currency)}</b>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>

          <section className="card">
            <h3>Line items</h3>
            <table>
              <thead>
                <tr>
                  <th>Result</th>
                  <th>Bank ref</th>
                  <th>Merchant</th>
                  <th className="num">Our ledger</th>
                  <th className="num">Bank</th>
                </tr>
              </thead>
              <tbody>
                {report.items.map((i, n) => (
                  <tr key={i.transactionRef + n} className={i.outcome === "MATCHED" ? "" : "row-bad"}>
                    <td>
                      <span className={`pill ${i.outcome === "MATCHED" ? "paid" : "expired"}`}>
                        {OUTCOME_LABEL[i.outcome]}
                      </span>
                    </td>
                    <td className="mono">{i.transactionRef}</td>
                    <td>{i.merchantId}</td>
                    <td className="num">{money(i.ledgerAmount, i.currency)}</td>
                    <td className="num">{money(i.bankAmount, i.currency)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        </>
      )}
    </div>
  );
}
