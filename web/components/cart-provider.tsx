"use client";

import { useRouter } from "next/navigation";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { api } from "@/lib/api";
import type { CartItem, Product } from "@/lib/types";

type Cart = {
  items: CartItem[];
  count: number;
  add: (productId: string, quantity: number) => Promise<void>;
  setQuantity: (productId: string, quantity: number) => Promise<void>;
  remove: (productId: string) => Promise<void>;
  reload: () => Promise<void>;
  replace: (items: CartItem[]) => void;
};

const CartContext = createContext<Cart | null>(null);

export function CartProvider({ initial, children }: { initial: CartItem[]; children: ReactNode }) {
  const [items, setItems] = useState(initial);

  const change = useCallback(async (request: Promise<{ items: CartItem[] }>) => {
    setItems((await request).items);
  }, []);
  const reload = useCallback(() => change(api("/cart")), [change]);

  const cart = useMemo<Cart>(
    () => ({
      items,
      count: items.reduce((sum, item) => sum + item.quantity, 0),
      add: (productId, quantity) => change(api("/cart/items", { method: "POST", body: { productId, quantity } })),
      setQuantity: (productId, quantity) =>
        change(api(`/cart/items/${productId}`, { method: "PUT", body: { quantity } })),
      remove: (productId) => change(api(`/cart/items/${productId}`, { method: "DELETE" })),
      reload,
      replace: setItems,
    }),
    [items, change, reload],
  );
  return <CartContext value={cart}>{children}</CartContext>;
}

/**
 * True while the cart holds something this page has no product data for. That happens after the browser's
 * Back button brings up an older copy of the page, so fresh data is requested right away.
 */
export function useStaleProducts(products: Product[]) {
  const { items } = useCart();
  const router = useRouter();
  const unknown = items
    .filter((item) => !products.some((product) => product.id === item.productId))
    .map((item) => item.productId)
    .join();
  useEffect(() => {
    if (unknown) router.refresh();
  }, [unknown, router]);
  return unknown !== "";
}

/** Replaces what the header started with, which is empty if the cart service was down at the time. */
export function CartSync({ items }: { items: CartItem[] }) {
  const { replace } = useCart();
  useEffect(() => replace(items), [items, replace]);
  return null;
}

export function useCart() {
  const cart = useContext(CartContext);
  if (!cart) throw new Error("useCart needs a CartProvider");
  return cart;
}
