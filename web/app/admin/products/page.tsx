import Image from "next/image";
import Link from "next/link";
import { StockEditor } from "@/components/stock-editor";
import { money } from "@/lib/format";
import { get } from "@/lib/gateway";
import type { ProductPage, StockLevel } from "@/lib/types";

export default async function AdminProductsPage() {
  const { items } = await get<ProductPage>("/api/products/all");
  const levels = await get<StockLevel[]>(`/api/inventory/levels?ids=${items.map((item) => item.id).join(",")}`).catch(
    () => null,
  );
  const levelOf = new Map(levels?.map((level) => [level.productId, level]));

  return (
    <>
      <div className="mt-8 flex items-center justify-between gap-4">
        <h1 className="text-4xl">Products</h1>
        <Link href="/admin/products/new" className="button">
          Add product
        </Link>
      </div>
      <div className="-mx-5 mt-8 overflow-x-auto px-5 sm:mx-0 sm:px-0">
        <table className="w-full min-w-2xl tabular-nums">
          <thead>
            <tr className="border-b border-ink text-left">
              <th className="pb-2.5 font-medium">Product</th>
              <th className="pb-2.5 text-right font-medium">Price</th>
              <th className="pb-2.5 text-right font-medium">On hold</th>
              <th className="pb-2.5 pl-10 font-medium">In stock</th>
            </tr>
          </thead>
          <tbody>
            {items.map((product) => (
              <tr key={product.id} className="border-b border-line">
                <td className="py-3">
                  <Link href={`/admin/products/${product.slug}`} className="group flex items-center gap-4">
                    <span className="relative h-14 w-11 shrink-0 overflow-hidden rounded-md bg-wash">
                      <Image src={product.image} alt="" fill sizes="3rem" className="object-cover" />
                    </span>
                    <span>
                      <span className="block font-medium group-hover:underline">{product.name}</span>
                      <span className="block text-sm text-muted capitalize">
                        {product.active ? product.category : `${product.category}, hidden`}
                      </span>
                    </span>
                  </Link>
                </td>
                <td className="py-3 text-right">{money(product.priceCents)}</td>
                <td className="py-3 text-right">{levels ? (levelOf.get(product.id)?.reserved ?? 0) : "–"}</td>
                <td className="py-3 pl-10">
                  {levels ? (
                    <StockEditor
                      productId={product.id}
                      name={product.name}
                      onHand={levelOf.get(product.id)?.onHand ?? 0}
                    />
                  ) : (
                    <span className="text-muted">Unavailable right now</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  );
}
