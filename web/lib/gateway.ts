import "server-only";
import { cookies, headers } from "next/headers";
import { notFound, redirect } from "next/navigation";
import { cache } from "react";
import { ACCESS_COOKIE, GATEWAY_URL, GUEST_COOKIE, REFRESH_COOKIE } from "./session";
import type { Availability, CartItem, Product, User } from "./types";

export function clientAddress(incoming: Headers) {
  return incoming.get("x-forwarded-for")?.split(",").pop()?.trim() ?? "127.0.0.1";
}

/** Headers that tell the gateway who is really asking. Without the address, all guests would share one rate limit. */
export async function identity(): Promise<Record<string, string>> {
  const [jar, incoming] = await Promise.all([cookies(), headers()]);
  const token = jar.get(ACCESS_COOKIE)?.value;
  const guest = jar.get(GUEST_COOKIE)?.value;
  return {
    "X-Forwarded-For": clientAddress(incoming),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(guest ? { "X-Guest-Id": guest } : {}),
  };
}

export async function get<T>(path: string): Promise<T> {
  const response = await fetch(GATEWAY_URL + path, { headers: await identity(), cache: "no-store" });
  if (response.status === 404) notFound();
  if (response.status === 401) redirect("/login");
  if (!response.ok) throw new Error(`GET ${path} answered ${response.status}`);
  return response.json();
}

const loadUser = cache(async (): Promise<User | null | "unavailable"> => {
  const jar = await cookies();
  // proxy.ts drops the refresh cookie when a session is really over. If it is still here without an access
  // token, the auth service could not be reached.
  if (!jar.has(ACCESS_COOKIE)) return jar.has(REFRESH_COOKIE) ? "unavailable" : null;
  const response = await fetch(`${GATEWAY_URL}/api/auth/me`, { headers: await identity(), cache: "no-store" }).catch(
    () => null,
  );
  if (response?.ok) return response.json();
  return response?.status === 401 || response?.status === 404 ? null : "unavailable";
});

export async function currentUser() {
  const user = await loadUser();
  return user === "unavailable" ? null : user;
}

export async function requireUser(returnTo: string) {
  const user = await loadUser();
  if (user === "unavailable") throw new Error("The auth service is not reachable");
  if (!user) redirect(`/login?next=${encodeURIComponent(returnTo)}`);
  return user;
}

export async function requireAdmin() {
  const user = await requireUser("/admin");
  if (user.role !== "ADMIN") notFound();
  return user;
}

export async function hasCart() {
  const jar = await cookies();
  return jar.has(ACCESS_COOKIE) || jar.has(GUEST_COOKIE);
}

export async function currentCart(): Promise<CartItem[]> {
  if (!(await hasCart())) return [];
  // The header shows the cart on every page, so a cart outage must not take the page down with it.
  const response = await fetch(`${GATEWAY_URL}/api/cart`, { headers: await identity(), cache: "no-store" }).catch(
    () => null,
  );
  return response?.ok ? (await response.json()).items : [];
}

/** Units left per product. Products are missing from the result when the inventory service is unreachable. */
export async function stockFor(products: Pick<Product, "id">[]): Promise<Record<string, number>> {
  if (products.length === 0) return {};
  const ids = products.map((product) => product.id).join(",");
  const response = await fetch(`${GATEWAY_URL}/api/inventory?ids=${ids}`, {
    headers: await identity(),
    cache: "no-store",
  }).catch(() => null);
  if (!response?.ok) return {};
  const levels: Availability[] = await response.json();
  return Object.fromEntries(levels.map((level) => [level.productId, level.available]));
}
