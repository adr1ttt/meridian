import Image from "next/image";
import Link from "next/link";
import { money } from "@/lib/format";
import type { Product } from "@/lib/types";

export function ProductCard({ product, stock }: { product: Product; stock?: number }) {
  const soldOut = stock === 0;
  return (
    <Link href={`/products/${product.slug}`} className="group block">
      <div className="relative aspect-4/5 overflow-hidden rounded-lg bg-wash">
        <Image
          src={product.image}
          alt={product.name}
          fill
          sizes="(min-width: 1024px) 22rem, 50vw"
          className={`object-cover transition-transform duration-500 group-hover:scale-103 ${soldOut ? "opacity-60" : ""}`}
        />
        {stock !== undefined && stock <= 3 && (
          <span className="absolute left-3 top-3 rounded-full bg-white px-3 py-1 text-sm font-medium">
            {soldOut ? "Sold out" : `${stock} left`}
          </span>
        )}
      </div>
      <div className="mt-3 flex justify-between gap-3">
        <h3 className="text-lg leading-snug">{product.name}</h3>
        <p className="pt-0.5 tabular-nums">{money(product.priceCents)}</p>
      </div>
    </Link>
  );
}

export function ProductGrid({ products, stock }: { products: Product[]; stock: Record<string, number> }) {
  return (
    <ul className="grid grid-cols-2 gap-x-4 gap-y-9 sm:gap-x-6 md:grid-cols-3 xl:grid-cols-4">
      {products.map((product) => (
        <li key={product.id}>
          <ProductCard product={product} stock={stock[product.id]} />
        </li>
      ))}
    </ul>
  );
}
