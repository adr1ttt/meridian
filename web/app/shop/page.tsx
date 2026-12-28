import type { Metadata } from "next";
import Link from "next/link";
import { ProductGrid } from "@/components/product-card";
import { ShopControls } from "@/components/shop-controls";
import { get, stockFor } from "@/lib/gateway";
import type { Category, ProductPage } from "@/lib/types";

export const metadata: Metadata = { title: "Shop" };

const PAGE_SIZE = 12;
const SORTS = ["NEWEST", "PRICE_ASC", "PRICE_DESC", "NAME"];

export default async function ShopPage({ searchParams }: PageProps<"/shop">) {
  const params = await searchParams;
  const one = (name: string) => (typeof params[name] === "string" ? (params[name] as string) : "");
  const q = one("q").slice(0, 100);
  const category = one("category");
  const sort = SORTS.includes(one("sort")) ? one("sort") : "NEWEST";
  const page = Math.min(Math.max(Number.parseInt(one("page"), 10) || 1, 1), 1000);

  const query = new URLSearchParams({ sort, page: String(page - 1), size: String(PAGE_SIZE) });
  if (q) query.set("q", q);
  if (category) query.set("category", category);

  const [result, categories] = await Promise.all([
    get<ProductPage>(`/api/products?${query}`),
    get<Category[]>("/api/categories"),
  ]);
  const stock = await stockFor(result.items);
  const pages = Math.ceil(result.total / PAGE_SIZE);
  const title = q ? `Results for “${q}”` : (categories.find((c) => c.slug === category)?.name ?? "Everything");

  const linkTo = (changes: Record<string, string>) => {
    const next = new URLSearchParams();
    for (const [key, value] of Object.entries({ q, category, sort, ...changes })) {
      if (value && !(key === "sort" && value === "NEWEST")) next.set(key, value);
    }
    return next.size ? `/shop?${next}` : "/shop";
  };

  return (
    <div className="page pt-10 sm:pt-14">
      <div className="flex flex-wrap items-baseline gap-x-4">
        <h1 className="text-4xl sm:text-5xl">{title}</h1>
        <p className="text-muted">
          {result.total} {result.total === 1 ? "product" : "products"}
        </p>
      </div>

      <div className="mt-7 flex flex-wrap items-center justify-between gap-4">
        <nav aria-label="Categories" className="-mx-5 flex gap-2 overflow-x-auto px-5 py-1 sm:mx-0 sm:px-0">
          {[{ slug: "", name: "All" }, ...categories].map((item) => (
            <Link
              key={item.slug}
              href={linkTo({ category: item.slug })}
              aria-current={item.slug === category ? "page" : undefined}
              className="flex h-11 shrink-0 items-center rounded-full border border-ink/25 px-5 transition-colors hover:border-ink aria-[current=page]:border-ink aria-[current=page]:bg-ink aria-[current=page]:text-white"
            >
              {item.name}
            </Link>
          ))}
        </nav>
        <ShopControls key={`${q}|${category}|${sort}`} q={q} category={category} sort={sort} />
      </div>

      <div className="mt-8">
        {result.items.length === 0 ? (
          <div className="rounded-lg bg-wash px-6 py-16 text-center">
            <p className="text-lg">Nothing matches that.</p>
            <Link href="/shop" className="link mt-3 inline-block">
              Show everything
            </Link>
          </div>
        ) : (
          <ProductGrid products={result.items} stock={stock} />
        )}
      </div>

      {pages > 1 && (
        <nav aria-label="Pages" className="mt-14 flex justify-center gap-2">
          {Array.from({ length: pages }, (_, index) => index + 1).map((number) => (
            <Link
              key={number}
              href={linkTo({ page: number === 1 ? "" : String(number) })}
              aria-current={number === page ? "page" : undefined}
              className="grid size-11 place-items-center rounded-full hover:bg-wash aria-[current=page]:bg-ink aria-[current=page]:text-white"
            >
              {number}
            </Link>
          ))}
        </nav>
      )}
    </div>
  );
}
