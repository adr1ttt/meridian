"use client";

import Image from "next/image";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";
import { api } from "@/lib/api";
import { money } from "@/lib/format";
import type { Order, OrderStatus } from "@/lib/types";
import { useCart } from "./cart-provider";
import { LocalTime } from "./local-time";
import { PaymentPanel } from "./payment-panel";
import { Totals } from "./totals";

// Steps between services take well under a second, waiting for the customer can take minutes.
const pollEvery: Partial<Record<OrderStatus, number>> = {
  PENDING: 700,
  STOCK_RESERVED: 700,
  CANCELLING: 700,
  AWAITING_PAYMENT: 4000,
};

const stepText: Record<string, string> = {
  PLACED: "Order placed",
  STOCK_RESERVED: "Items set aside for you",
  PAID: "Payment received",
  CONFIRMED: "Order confirmed",
  STOCK_RELEASED: "Items put back on sale",
  CANCELLED: "Order cancelled",
};

function headline(order: Order): [string, string] {
  switch (order.status) {
    case "PENDING":
      return ["Checking stock", "This takes a moment."];
    case "STOCK_RESERVED":
    case "AWAITING_PAYMENT":
      return ["Your items are on hold", "Pay to confirm the order."];
    case "CONFIRMED":
      return ["Thank you, it is confirmed", `We sent the details to ${order.customerEmail}.`];
    case "CANCELLING":
      return ["Cancelling the order", "This takes a moment."];
    case "CANCELLED":
      switch (order.cancelReason) {
        case "OUT_OF_STOCK":
          return ["Someone was faster", "An item sold out before we could set it aside. You were not charged."];
        case "PAYMENT_FAILED":
          return ["The payment did not go through", "The items are back on sale. You were not charged."];
        case "HOLD_EXPIRED":
          return ["The hold ran out", "The items are back on sale. You were not charged."];
        default:
          return ["Order cancelled", "You were not charged."];
      }
  }
}

export function OrderView({ initial, canPay }: { initial: Order; canPay: boolean }) {
  const [order, setOrder] = useState(initial);
  const { reload } = useCart();

  const refresh = useCallback(async () => {
    try {
      setOrder(await api<Order>(`/orders/${initial.id}`));
    } catch {
      // Try again on the next tick.
    }
  }, [initial.id]);

  useEffect(() => {
    const interval = pollEvery[order.status];
    if (!interval) return;
    const timer = setInterval(refresh, interval);
    return () => clearInterval(timer);
  }, [order.status, refresh]);

  // The cart service drops paid items on its own a moment after the order is confirmed.
  useEffect(() => {
    if (order.status !== "CONFIRMED" || initial.status === "CONFIRMED") return;
    const timer = setTimeout(() => reload().catch(() => {}), 1200);
    return () => clearTimeout(timer);
  }, [order.status, initial.status, reload]);

  const [title, text] = headline(order);
  const open = order.status === "AWAITING_PAYMENT" || order.status === "STOCK_RESERVED";

  return (
    <>
      <p className="text-muted">
        Order {order.number}, <LocalTime at={order.createdAt} />
      </p>
      <div aria-live="polite">
        <h1 className="mt-2 text-4xl sm:text-5xl">{title}</h1>
        <p className="mt-3 text-lg">{text}</p>
      </div>
      {order.status === "CONFIRMED" && (
        <Link href={`/orders/${order.id}/invoice`} className="button mt-6">
          View invoice
        </Link>
      )}
      {order.status === "CANCELLED" && canPay && (
        <Link href="/cart" className="button mt-6">
          Back to your cart
        </Link>
      )}

      <div className="mt-10 grid items-start gap-x-14 gap-y-10 lg:grid-cols-[1fr_22rem]">
        <div className="space-y-10">
          {open && canPay && <PaymentPanel order={order} onChange={refresh} />}
          <section>
            <h2 className="text-2xl">What happened so far</h2>
            <ol className="mt-5">
              {order.history.map((step, index) => (
                <li key={index} className="relative flex justify-between gap-6 pb-5 pl-7 last:pb-0">
                  {index < order.history.length - 1 && (
                    <span className="absolute left-[5px] top-3 h-full w-0.5 bg-clay" aria-hidden />
                  )}
                  <span className="absolute left-0 top-1.5 size-3 rounded-full bg-clay" aria-hidden />
                  <span>{stepText[step.step] ?? step.step}</span>
                  <LocalTime at={step.at} className="text-muted tabular-nums" />
                </li>
              ))}
            </ol>
          </section>
        </div>

        <aside className="rounded-lg bg-wash p-6">
          <ul className="space-y-4 border-b border-ink/15 pb-5">
            {order.lines.map((line) => (
              <li key={line.productId} className="flex gap-4">
                <span className="relative h-18 w-14 shrink-0 overflow-hidden rounded-md bg-white">
                  <Image src={line.image} alt="" fill sizes="4rem" className="object-cover" />
                </span>
                <span className="flex-1">
                  <Link href={`/products/${line.slug}`} className="font-medium hover:underline">
                    {line.name}
                  </Link>
                  <span className="block text-muted">Quantity {line.quantity}</span>
                </span>
                <span className="tabular-nums">{money(line.unitPriceCents * line.quantity, order.currency)}</span>
              </li>
            ))}
          </ul>
          <div className="pt-5">
            <Totals subtotal={order.subtotalCents} shipping={order.shippingCents} currency={order.currency} />
          </div>
          <address className="mt-6 border-t border-ink/15 pt-5 not-italic">
            <span className="mb-1 block text-muted">Delivery to</span>
            {order.address.name}
            <br />
            {order.address.line1}
            {order.address.line2 && `, ${order.address.line2}`}
            <br />
            {order.address.postcode} {order.address.city}
            <br />
            {order.address.country}
          </address>
        </aside>
      </div>
    </>
  );
}
