import { NextResponse, type NextRequest } from "next/server";
import { identity } from "@/lib/gateway";
import { sameOrigin } from "@/lib/origin";
import { GATEWAY_URL } from "@/lib/session";

const ALLOWED = new Set(["products", "categories", "cart", "inventory", "orders", "payments", "notifications"]);

/** Passes browser calls to the gateway with the token from the cookie. Auth calls go through /api/session. */
async function forward(request: NextRequest, context: RouteContext<"/api/[...path]">) {
  const { path } = await context.params;
  if (!ALLOWED.has(path[0])) return NextResponse.json({ detail: "Not found" }, { status: 404 });
  if (request.method !== "GET" && !sameOrigin(request)) {
    return NextResponse.json({ detail: "Cross-site request refused" }, { status: 403 });
  }

  const headers = new Headers(await identity());
  for (const name of ["content-type", "idempotency-key"]) {
    const value = request.headers.get(name);
    if (value) headers.set(name, value);
  }
  const target = `${GATEWAY_URL}/api/${path.map(encodeURIComponent).join("/")}${request.nextUrl.search}`;
  try {
    const response = await fetch(target, {
      method: request.method,
      headers,
      body: request.method === "GET" ? undefined : await request.text(),
      cache: "no-store",
    });
    return new NextResponse(response.status === 204 ? null : await response.text(), {
      status: response.status,
      headers: { "Content-Type": response.headers.get("content-type") ?? "application/json" },
    });
  } catch {
    return NextResponse.json({ detail: "The store is not responding. Try again shortly." }, { status: 502 });
  }
}

export { forward as GET, forward as POST, forward as PUT, forward as DELETE };
