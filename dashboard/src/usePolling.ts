import { useEffect, useRef } from "react";

/** Calls fn now and every intervalMs while enabled. */
export function usePolling(fn: () => void | Promise<void>, intervalMs: number, enabled = true) {
  const saved = useRef(fn);
  saved.current = fn;
  useEffect(() => {
    if (!enabled) return;
    void saved.current();
    const id = window.setInterval(() => void saved.current(), intervalMs);
    return () => window.clearInterval(id);
  }, [intervalMs, enabled]);
}
