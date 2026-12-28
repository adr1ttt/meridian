import Image from "next/image";
import Link from "next/link";
import { ProductGrid } from "@/components/product-card";
import { FREE_SHIPPING_FROM_CENTS, money } from "@/lib/format";
import { get, stockFor } from "@/lib/gateway";
import type { Category, ProductPage } from "@/lib/types";
import hero from "@/public/hero.webp";

const categoryImage: Record<string, string> = {
  lighting: "globe-lamp",
  time: "arch-desk-clock",
  desk: "brass-pen",
  table: "nesting-bowls",
  home: "bottle-vase",
};

export default async function HomePage() {
  const [featured, categories, latest] = await Promise.all([
    get<ProductPage>("/api/products?featured=true&size=4"),
    get<Category[]>("/api/categories"),
    get<ProductPage>("/api/products?size=12"),
  ]);
  const newest = latest.items.filter((product) => !product.featured).slice(0, 8);
  const stock = await stockFor([...featured.items, ...newest]);

  return (
    <>
      <section className="relative overflow-hidden bg-linear-to-b from-[#cb6538] to-[#dd8460] lg:h-[min(46rem,calc(100dvh-4rem))]">
        <Image
          src={hero}
          alt="A globe, a clock, a teapot and a lamp on terracotta blocks"
          priority
          placeholder="blur"
          sizes="100vw"
          className="aspect-3/2 w-full object-cover object-[62%_100%] max-lg:mt-64 max-sm:mt-72 lg:absolute lg:inset-0 lg:h-full lg:object-[50%_80%]"
        />
        <div className="absolute inset-x-0 top-0">
          <div className="page pt-10 lg:pt-16">
            <h1 className="max-w-md text-5xl leading-none sm:text-6xl">Good things for the table, desk and wall</h1>
            <Link href="/shop" className="button mt-7">
              Shop everything
            </Link>
          </div>
        </div>
      </section>

      <section className="page pt-16 sm:pt-20">
        <h2 className="text-3xl">Pieces we would start with</h2>
        <div className="mt-7">
          <ProductGrid products={featured.items} stock={stock} />
        </div>
      </section>

      <section className="page pt-20 sm:pt-24">
        <h2 className="text-3xl">Browse by category</h2>
        <ul className="mt-7 grid grid-cols-2 gap-4 sm:grid-cols-3 lg:grid-cols-5">
          {categories.map((category) => (
            <li key={category.slug} className="max-sm:last:col-span-2">
              <Link
                href={`/shop?category=${category.slug}`}
                className="group relative block h-64 overflow-hidden rounded-lg bg-wash sm:h-80"
              >
                <Image
                  src={`/products/${categoryImage[category.slug] ?? "dome-lamp"}.webp`}
                  alt=""
                  fill
                  sizes="(min-width: 1024px) 16rem, 50vw"
                  className="object-cover transition-transform duration-500 group-hover:scale-103"
                />
                <span className="absolute bottom-3 left-3 rounded-full bg-white px-4 py-1.5 font-medium">
                  {category.name}
                </span>
              </Link>
            </li>
          ))}
        </ul>
      </section>

      <section className="mt-20 bg-ochre sm:mt-24">
        <dl className="page grid gap-x-12 gap-y-8 py-14 md:grid-cols-3">
          {[
            ["Yours while you pay", "We set your items aside for 15 minutes once you place the order."],
            [`Free delivery from ${money(FREE_SHIPPING_FROM_CENTS)}`, "Smaller orders pay a flat $9."],
            ["Charged once", "Press pay as often as you like. An order can only be paid one time."],
          ].map(([title, text]) => (
            <div key={title}>
              <dt className="font-display text-2xl font-semibold tracking-tight">{title}</dt>
              <dd className="mt-2 max-w-xs">{text}</dd>
            </div>
          ))}
        </dl>
      </section>

      <section className="page pt-20 sm:pt-24">
        <div className="flex items-baseline justify-between gap-4">
          <h2 className="text-3xl">Newest</h2>
          <Link href="/shop" className="link">
            See all
          </Link>
        </div>
        <div className="mt-7">
          <ProductGrid products={newest} stock={stock} />
        </div>
      </section>
    </>
  );
}
