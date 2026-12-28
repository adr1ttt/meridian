import type { Metadata } from "next";
import { CartSync } from "@/components/cart-provider";
import { CartView } from "@/components/cart-view";
import { cartWithProducts } from "@/lib/cart-products";

export const metadata: Metadata = { title: "Cart" };

export default async function CartPage() {
  const { items, products, stock } = await cartWithProducts();
  return (
    <div className="page pt-10 sm:pt-14">
      <CartSync items={items} />
      <h1 className="text-4xl sm:text-5xl">Your cart</h1>
      <CartView products={products} stock={stock} />
    </div>
  );
}
