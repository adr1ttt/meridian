import "server-only";
import { get, hasCart, stockFor } from "./gateway";
import type { CartItem, Product } from "./types";

/** The cart service only knows ids and quantities. Names, prices and stock come from their own services. */
export async function cartWithProducts() {
  const { items } = (await hasCart()) ? await get<{ items: CartItem[] }>("/api/cart") : { items: [] };
  if (items.length === 0) return { items, products: [], stock: {} };
  const products = await get<Product[]>(`/api/products/batch?ids=${items.map((item) => item.productId).join(",")}`);
  return { items, products, stock: await stockFor(products) };
}
