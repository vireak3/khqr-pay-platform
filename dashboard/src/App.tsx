import { useState } from "react";
import Checkout from "./pages/Checkout";
import Transactions from "./pages/Transactions";
import Settlement from "./pages/Settlement";
import Notifications from "./pages/Notifications";

const TABS = [
  { id: "checkout", label: "Checkout" },
  { id: "transactions", label: "Transactions" },
  { id: "settlement", label: "Settlement" },
  { id: "notifications", label: "Webhooks" },
] as const;

type TabId = (typeof TABS)[number]["id"];

export default function App() {
  const [tab, setTab] = useState<TabId>("checkout");
  return (
    <div className="shell">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">KHQR</span>
          <span className="brand-name">Pay Platform</span>
          <span className="badge">sandbox</span>
        </div>
        <nav>
          {TABS.map((t) => (
            <button key={t.id} className={tab === t.id ? "tab active" : "tab"} onClick={() => setTab(t.id)}>
              {t.label}
            </button>
          ))}
        </nav>
      </header>
      <main>
        {tab === "checkout" && <Checkout />}
        {tab === "transactions" && <Transactions />}
        {tab === "settlement" && <Settlement />}
        {tab === "notifications" && <Notifications />}
      </main>
      <footer className="demo-note">
        Demo with simulated payments. Not connected to Bakong or any bank.
      </footer>
    </div>
  );
}
