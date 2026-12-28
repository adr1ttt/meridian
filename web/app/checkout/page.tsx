import type { Metadata } from "next";
import { redirect } from "next/navigation";
import { CartSync } from "@/components/cart-provider";
import { CheckoutForm } from "@/components/checkout-form";
import { cartWithProducts } from "@/lib/cart-products";
import { requireUser } from "@/lib/gateway";

export const metadata: Metadata = { title: "Check out" };

export default async function CheckoutPage() {
  const user = await requireUser("/checkout");
  const { items, products } = await cartWithProducts();
  if (products.length === 0) redirect("/cart");
  return (
    <div className="page pt-10 sm:pt-14">
      <CartSync items={items} />
      <h1 className="text-4xl sm:text-5xl">Check out</h1>
      <CheckoutForm products={products} name={user.name} />
    </div>
  );
}
