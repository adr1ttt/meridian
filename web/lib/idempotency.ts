import { useMemo } from "react";

/**
 * Gives the same key for the same request until reset, so a retry after a lost response is recognised
 * by the server instead of being carried out twice. Kept for the tab, because people reload when a page hangs.
 */
export function useIdempotencyKey(name: string) {
  return useMemo(() => {
    const slot = `idempotency-${name}`;
    return {
      keyFor(request: unknown) {
        const text = JSON.stringify(request);
        const saved = JSON.parse(sessionStorage.getItem(slot) ?? "{}");
        if (saved.request === text) return saved.key as string;
        const key = crypto.randomUUID();
        sessionStorage.setItem(slot, JSON.stringify({ request: text, key }));
        return key;
      },
      reset() {
        sessionStorage.removeItem(slot);
      },
    };
  }, [name]);
}
