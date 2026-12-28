import type { Metadata } from "next";
import Image from "next/image";
import Link from "next/link";
import { cache } from "react";
import { AddToCart } from "@/components/add-to-cart";
import { ProductGrid } from "@/components/product-card";
import { money } from "@/lib/format";
import { get, stockFor } from "@/lib/gateway";
import type { Product, ProductPage } from "@/lib/types";

const loadProduct = cache((slug: string) => get<Product>(`/api/products/${encodeURIComponent(slug)}`));

export async function generateMetadata({ params }: PageProps<"/products/[slug]">): Promise<Metadata> {
  const product = await loadProduct((await params).slug);
  return { title: product.name, description: product.summary };
}

export default async function ProductPageView({ params }: PageProps<"/products/[slug]">) {
  const product = await loadProduct((await params).slug);
  const siblings = await get<ProductPage>(`/api/products?category=${product.category}&size=5`);
  const related = siblings.items.filter((item) => item.id !== product.id).slice(0, 4);
  const stock = await stockFor([product, ...related]);

  return (
    <div className="page pt-6 sm:pt-10">
      <div className="grid gap-x-14 gap-y-8 lg:grid-cols-[1.15fr_1fr]">
        <div className="relative aspect-square overflow-hidden rounded-lg bg-wash lg:aspect-4/5 lg:max-h-[calc(100dvh-9rem)] lg:w-full">
          <Image
            src={product.image}
            alt={product.name}
            fill
            priority
            sizes="(min-width: 1024px) 42rem, 100vw"
            className="object-cover"
          />
        </div>
        <div className="lg:pt-6">
          <Link href={`/shop?category=${product.category}`} className="link text-muted capitalize">
            {product.category}
          </Link>
          <h1 className="mt-3 text-4xl sm:text-5xl">{product.name}</h1>
          <p className="mt-3 text-2xl tabular-nums">{money(product.priceCents)}</p>
          <p className="mt-6 max-w-md text-lg">{product.summary}</p>
          <p className="mt-3 max-w-md text-muted">{product.description}</p>
          <AddToCart productId={product.id} stock={stock[product.id]} />
          <dl className="mt-10 max-w-md divide-y divide-line border-y border-line">
            {[
              ["Material", product.material],
              ["Size", product.dimensions],
            ].map(([label, value]) => (
              <div key={label} className="flex gap-6 py-3.5">
                <dt className="w-24 shrink-0 text-muted">{label}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        </div>
      </div>
      {related.length > 0 && (
        <section className="pt-20">
          <h2 className="text-3xl">
            More in <span className="capitalize">{product.category}</span>
          </h2>
          <div className="mt-7">
            <ProductGrid products={related} stock={stock} />
          </div>
        </section>
      )}
    </div>
  );
}
