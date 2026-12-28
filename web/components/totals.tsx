import { FREE_SHIPPING_FROM_CENTS, SHIPPING_CENTS, money } from "@/lib/format";

export function shippingFor(subtotalCents: number) {
  return subtotalCents >= FREE_SHIPPING_FROM_CENTS ? 0 : SHIPPING_CENTS;
}

export function Totals({ subtotal, shipping, currency }: { subtotal: number; shipping: number; currency?: string }) {
  return (
    <dl className="space-y-2 tabular-nums">
      <div className="flex justify-between">
        <dt>Subtotal</dt>
        <dd>{money(subtotal, currency)}</dd>
      </div>
      <div className="flex justify-between">
        <dt>Delivery</dt>
        <dd>{shipping === 0 ? "Free" : money(shipping, currency)}</dd>
      </div>
      <div className="flex justify-between border-t border-ink/15 pt-3 text-lg font-semibold">
        <dt>Total</dt>
        <dd>{money(subtotal + shipping, currency)}</dd>
      </div>
    </dl>
  );
}
