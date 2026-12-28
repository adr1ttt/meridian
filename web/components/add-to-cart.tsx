"use client";

import { Check } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useCart } from "./cart-provider";
import { Quantity } from "./quantity";

export function AddToCart({ productId, stock }: { productId: string; stock?: number }) {
  const cart = useCart();
  const [quantity, setQuantity] = useState(1);
  const [state, setState] = useState<"idle" | "adding" | "added">("idle");
  const [error, setError] = useState("");

  if (stock === 0) {
    return <p className="mt-8 w-fit rounded-full bg-wash px-6 py-3 font-medium">Sold out for now</p>;
  }

  async function add() {
    setState("adding");
    setError("");
    try {
      await cart.add(productId, quantity);
      setState("added");
    } catch (failure) {
      setState("idle");
      setError((failure as Error).message);
    }
  }

  return (
    <div className="mt-8">
      <div className="flex flex-wrap items-center gap-3">
        <Quantity
          label="Quantity"
          value={quantity}
          max={stock}
          onChange={(value) => {
            setQuantity(value);
            setState("idle");
          }}
        />
        <button type="button" className="button min-w-44" onClick={add} disabled={state === "adding"}>
          {state === "added" ? (
            <>
              <Check className="size-4" aria-hidden /> Added
            </>
          ) : (
            "Add to cart"
          )}
        </button>
        {state === "added" && (
          <Link href="/cart" className="link ml-2">
            View cart
          </Link>
        )}
      </div>
      <p className="mt-4 h-6 text-muted" role="status">
        {error ? (
          <span className="text-danger">{error}</span>
        ) : stock !== undefined && stock <= 5 ? (
          `Only ${stock} left`
        ) : stock !== undefined ? (
          "In stock"
        ) : null}
      </p>
    </div>
  );
}
