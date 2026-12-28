import { notFound } from "next/navigation";
import { ProductForm } from "@/components/product-form";
import { get } from "@/lib/gateway";
import type { Category, ProductPage } from "@/lib/types";

/** The last part of the address is a product's slug, or "new". */
export default async function EditProductPage({ params }: PageProps<"/admin/products/[slug]">) {
  const { slug } = await params;
  const [categories, all] = await Promise.all([
    get<Category[]>("/api/categories"),
    get<ProductPage>("/api/products/all"),
  ]);
  const product = all.items.find((item) => item.slug === slug);
  if (!product && slug !== "new") notFound();
  return (
    <>
      <h1 className="mt-8 text-4xl">{product ? product.name : "New product"}</h1>
      <ProductForm product={product} categories={categories} />
    </>
  );
}
