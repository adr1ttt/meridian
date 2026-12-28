"use client";

import Image from "next/image";
import Link from "next/link";
import { useState } from "react";
import { FREE_SHIPPING_FROM_CENTS, money } from "@/lib/format";
import type { Product } from "@/lib/types";
import { useCart, useStaleProducts } from "./cart-provider";
import { Quantity } from "./quantity";
import { Totals, shippingFor } from "./totals";

export function CartView({ products, stock }: { products: Product[]; stock: Record<string, number> }) {
  const cart = useCart();
  const [busy, setBusy] = useState("");
  const [error, setError] = useState("");

  const lines = products.flatMap((product) => {
    const item = cart.items.find((candidate) => candidate.productId === product.id);
    return item ? [{ product, quantity: item.quantity }] : [];
  });

  const incomplete = useStaleProducts(products);

  if (lines.length === 0 && incomplete) return <p className="mt-8 text-lg text-muted">Loading your cart…</p>;
  if (lines.length === 0) {
    return (
      <div className="mt-8 rounded-lg bg-wash px-6 py-16 text-center">
        <p className="text-lg">There is nothing in it yet.</p>
        <Link href="/shop" className="button mt-6">
          Go to the shop
        </Link>
      </div>
    );
  }

  async function run(productId: string, change: Promise<void>) {
    setBusy(productId);
    setError("");
    try {
      await change;
    } catch (failure) {
      setError((failure as Error).message);
    } finally {
      setBusy("");
    }
  }

  const problem = (product: Product, quantity: number) => {
    if (!product.active) return "No longer sold";
    const left = stock[product.id];
    if (left === undefined || quantity <= left) return "";
    return left === 0 ? "Sold out" : `Only ${left} left`;
  };

  const subtotal = lines.reduce((sum, line) => sum + line.product.priceCents * line.quantity, 0);
  const blocked = lines.some((line) => problem(line.product, line.quantity));
  const missing = FREE_SHIPPING_FROM_CENTS - subtotal;

  return (
    <div className="mt-8 grid items-start gap-x-14 gap-y-10 lg:grid-cols-[1fr_22rem]">
      <ul className="divide-y divide-line border-y border-line">
        {lines.map(({ product, quantity }) => (
          <li key={product.id} className="flex gap-4 py-5 sm:gap-6">
            <Link
              href={`/products/${product.slug}`}
              className="relative h-32 w-26 shrink-0 overflow-hidden rounded-lg bg-wash"
            >
              <Image src={product.image} alt="" fill sizes="7rem" className="object-cover" />
            </Link>
            <div className="flex min-w-0 flex-1 flex-col">
              <div className="flex justify-between gap-4">
                <Link href={`/products/${product.slug}`} className="font-display text-xl font-semibold tracking-tight">
                  {product.name}
                </Link>
                <p className="tabular-nums">{money(product.priceCents * quantity)}</p>
              </div>
              <p className="text-danger">{problem(product, quantity)}</p>
              <div className="mt-auto flex flex-wrap items-center gap-x-5 gap-y-2">
                <Quantity
                  label={`Quantity of ${product.name}`}
                  value={quantity}
                  max={stock[product.id]}
                  disabled={busy === product.id}
                  onChange={(value) => run(product.id, cart.setQuantity(product.id, value))}
                />
                <button
                  type="button"
                  className="link py-2"
                  disabled={busy === product.id}
                  onClick={() => run(product.id, cart.remove(product.id))}
                >
                  Remove
                </button>
              </div>
            </div>
          </li>
        ))}
      </ul>

      <aside className="rounded-lg bg-wash p-6 lg:sticky lg:top-24">
        <Totals subtotal={subtotal} shipping={shippingFor(subtotal)} />
        {missing > 0 && <p className="mt-4 text-muted">Add {money(missing)} for free delivery.</p>}
        {blocked ? (
          <p className="mt-6 font-medium text-danger">Change the items marked in red to go on.</p>
        ) : (
          <Link href="/checkout" className="button mt-6 w-full">
            Check out
          </Link>
        )}
        <p role="alert" className="mt-3 text-danger empty:hidden">
          {error}
        </p>
      </aside>
    </div>
  );
}
