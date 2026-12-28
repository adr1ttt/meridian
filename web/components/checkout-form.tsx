"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { ApiError, api } from "@/lib/api";
import { money } from "@/lib/format";
import { useIdempotencyKey } from "@/lib/idempotency";
import type { Order, Product } from "@/lib/types";
import { useCart, useStaleProducts } from "./cart-provider";
import { TextField } from "./text-field";
import { Totals, shippingFor } from "./totals";

export function CheckoutForm({ products, name }: { products: Product[]; name: string }) {
  const router = useRouter();
  const { items } = useCart();
  const idempotency = useIdempotencyKey("checkout");
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState<Record<string, string>>({});

  const lines = products.flatMap((product) => {
    const item = items.find((candidate) => candidate.productId === product.id);
    return item ? [{ product, quantity: item.quantity }] : [];
  });
  const incomplete = useStaleProducts(products);
  const subtotal = lines.reduce((sum, line) => sum + line.product.priceCents * line.quantity, 0);

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = Object.fromEntries(new FormData(event.currentTarget)) as Record<string, string>;
    const body = {
      items: lines.map((line) => ({ productId: line.product.id, quantity: line.quantity })),
      address: { ...form, line2: form.line2 || null },
    };
    setSending(true);
    setError("");
    setFields({});
    try {
      const order = await api<Order>("/orders", { method: "POST", body, idempotencyKey: idempotency.keyFor(body) });
      idempotency.reset();
      router.push(`/orders/${order.id}`);
    } catch (failure) {
      setSending(false);
      if (failure instanceof ApiError && failure.status === 401) {
        router.push("/login?next=/checkout");
        return;
      }
      setError((failure as Error).message);
      if (failure instanceof ApiError) {
        const invalid = Object.entries(failure.problem.fields ?? {});
        setFields(Object.fromEntries(invalid.map(([field, text]) => [field.replace("address.", ""), text])));
      }
    }
  }

  return (
    <form method="post" onSubmit={submit} className="mt-8 grid items-start gap-x-14 gap-y-10 lg:grid-cols-[1fr_22rem]">
      <fieldset disabled={sending} className="grid max-w-2xl gap-5 sm:grid-cols-2">
        <legend className="mb-5 font-display text-2xl font-semibold tracking-tight">Where should it go?</legend>
        <div className="sm:col-span-2">
          <TextField label="Full name" name="name" defaultValue={name} autoComplete="name" error={fields.name} />
        </div>
        <div className="sm:col-span-2">
          <TextField label="Address" name="line1" autoComplete="address-line1" error={fields.line1} />
        </div>
        <div className="sm:col-span-2">
          <TextField
            label="Flat, floor or company"
            name="line2"
            autoComplete="address-line2"
            optional
            error={fields.line2}
          />
        </div>
        <TextField label="Postcode" name="postcode" autoComplete="postal-code" error={fields.postcode} />
        <TextField label="City" name="city" autoComplete="address-level2" error={fields.city} />
        <div className="sm:col-span-2">
          <TextField label="Country" name="country" autoComplete="country-name" error={fields.country} />
        </div>
      </fieldset>

      <aside className="rounded-lg bg-wash p-6 lg:sticky lg:top-24">
        <ul className="mb-5 space-y-2 border-b border-ink/15 pb-5">
          {lines.map(({ product, quantity }) => (
            <li key={product.id} className="flex justify-between gap-4 tabular-nums">
              <span>
                {quantity} × {product.name}
              </span>
              {money(product.priceCents * quantity)}
            </li>
          ))}
        </ul>
        <Totals subtotal={subtotal} shipping={shippingFor(subtotal)} />
        <button type="submit" className="button mt-6 w-full" disabled={sending || incomplete || lines.length === 0}>
          {sending ? "Placing order…" : "Place order"}
        </button>
        <p className="mt-3 text-muted">You pay in the next step. We hold the items for you until then.</p>
        <p role="alert" className="mt-3 text-danger empty:hidden">
          {error}
        </p>
      </aside>
    </form>
  );
}
