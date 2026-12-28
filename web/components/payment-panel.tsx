"use client";

import { LoaderCircle } from "lucide-react";
import { useEffect, useState } from "react";
import { ApiError, api } from "@/lib/api";
import { money } from "@/lib/format";
import { useIdempotencyKey } from "@/lib/idempotency";
import type { Order, Payment, PaymentAttempt } from "@/lib/types";

const cards = [
  { token: "tok_visa", name: "Visa 4242", note: "Goes through" },
  { token: "tok_mastercard", name: "Mastercard 4444", note: "Goes through" },
  { token: "tok_declined", name: "Visa 0002", note: "Gets declined" },
  { token: "tok_no_funds", name: "Visa 9995", note: "Not enough money" },
];

export function PaymentPanel({ order, onChange }: { order: Order; onChange: () => Promise<void> }) {
  const [card, setCard] = useState(cards[0].token);
  const [busy, setBusy] = useState<"" | "paying" | "cancelling">("");
  const [error, setError] = useState("");
  const idempotency = useIdempotencyKey(`pay-${order.id}`);
  const ready = order.status === "AWAITING_PAYMENT";

  async function pay() {
    setBusy("paying");
    setError("");
    try {
      const body = { cardToken: card };
      const first = await api<PaymentAttempt>(`/payments/${order.id}`, {
        method: "POST",
        body,
        idempotencyKey: idempotency.keyFor(body),
      });
      const attempt = await settled(order.id, first);
      if (attempt.status === "DECLINED") {
        idempotency.reset();
        const { attemptsLeft } = await api<Payment>(`/payments/${order.id}`);
        const left = attemptsLeft === 1 ? "1 try left" : `${attemptsLeft} tries left`;
        setError(attemptsLeft > 0 ? `${attempt.declineReason}. ${left}.` : `${attempt.declineReason}.`);
        await onChange();
        if (attemptsLeft > 0) setBusy("");
        return;
      }
      await onChange(); // stay busy: the confirmation replaces this panel
    } catch (failure) {
      setBusy("");
      setError((failure as Error).message);
      if (failure instanceof ApiError && failure.status === 409) await onChange();
    }
  }

  async function cancel() {
    setBusy("cancelling");
    setError("");
    try {
      await api(`/orders/${order.id}/cancel`, { method: "POST", body: {} });
      await onChange();
    } catch (failure) {
      setBusy("");
      setError((failure as Error).message);
    }
  }

  return (
    <section className="rounded-lg border border-ink/20 p-5 sm:p-7">
      <div className="flex items-baseline justify-between gap-4">
        <h2 className="text-2xl">Pay with a test card</h2>
        {order.holdExpiresAt && <Countdown until={order.holdExpiresAt} />}
      </div>
      <fieldset disabled={busy !== ""} className="mt-5 grid gap-3 sm:grid-cols-2">
        <legend className="sr-only">Card</legend>
        {cards.map((option) => (
          <label
            key={option.token}
            className="flex cursor-pointer items-center gap-3 rounded-lg border border-ink/25 px-4 py-3.5 transition-colors hover:border-ink has-checked:border-ink has-checked:bg-wash has-focus-visible:outline-2 has-focus-visible:outline-offset-3"
          >
            <input
              type="radio"
              name="card"
              value={option.token}
              checked={card === option.token}
              onChange={() => setCard(option.token)}
              className="size-4 accent-ink outline-none"
            />
            <span>
              <span className="block font-medium">{option.name}</span>
              <span className="block text-sm text-muted">{option.note}</span>
            </span>
          </label>
        ))}
      </fieldset>
      <p role="alert" className="mt-4 text-danger empty:hidden">
        {error}
      </p>
      <div className="mt-6 flex flex-wrap gap-3">
        <button type="button" className="button min-w-44" onClick={pay} disabled={!ready || busy !== ""}>
          {busy === "paying" ? (
            <>
              <LoaderCircle className="size-4 animate-spin" aria-hidden /> Paying…
            </>
          ) : (
            `Pay ${money(order.totalCents, order.currency)}`
          )}
        </button>
        <button type="button" className="button-quiet" onClick={cancel} disabled={!ready || busy !== ""}>
          Cancel order
        </button>
      </div>
    </section>
  );
}

/** A repeated click can find the first one still running. Waits until that one has an answer. */
async function settled(orderId: string, attempt: PaymentAttempt): Promise<PaymentAttempt> {
  let current = attempt;
  for (let i = 0; i < 60 && current.status === "PROCESSING"; i++) {
    await new Promise((resolve) => setTimeout(resolve, 1000));
    const { attempts } = await api<Payment>(`/payments/${orderId}`);
    current = attempts.find((candidate) => candidate.id === attempt.id) ?? current;
  }
  if (current.status === "PROCESSING") throw new Error("The bank is slow to answer. Reload the page in a minute.");
  return current;
}

function Countdown({ until }: { until: string }) {
  const [seconds, setSeconds] = useState<number | null>(null);
  useEffect(() => {
    const tick = () => setSeconds(Math.max(0, Math.round((Date.parse(until) - Date.now()) / 1000)));
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
  }, [until]);
  if (seconds === null) return null;
  return (
    <p className="shrink-0 rounded-full bg-ochre px-3 py-1 font-medium tabular-nums">
      <span className="max-sm:sr-only">On hold for </span>
      {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, "0")}
    </p>
  );
}
