import { NextResponse, type NextRequest } from "next/server";
import {
  ACCESS_COOKIE,
  GATEWAY_URL,
  GUEST_COOKIE,
  REFRESH_COOKIE,
  accessCookie,
  guestCookie,
  refreshCookie,
} from "./lib/session";
import type { Tokens } from "./lib/types";

/** Runs before every page and API call: renews an expired session and gives guests a cart id. */
export async function proxy(request: NextRequest) {
  const { cookies } = request;
  const refreshToken = cookies.get(REFRESH_COOKIE)?.value;

  if (!cookies.has(ACCESS_COOKIE) && refreshToken) {
    const response = await fetch(`${GATEWAY_URL}/api/auth/refresh`, {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "X-Forwarded-For": request.headers.get("x-forwarded-for")?.split(",").pop()?.trim() ?? "127.0.0.1",
      },
      body: JSON.stringify({ refreshToken }),
    }).catch(() => null);

    if (response?.ok) {
      const tokens: Tokens = await response.json();
      const renewed = [accessCookie(tokens), refreshCookie(tokens)];
      renewed.forEach((cookie) => cookies.set(cookie.name, cookie.value));
      const next = NextResponse.next({ request });
      renewed.forEach((cookie) => next.cookies.set(cookie));
      return next;
    }
    if (response?.status === 401) {
      cookies.delete(REFRESH_COOKIE);
      const next = NextResponse.next({ request });
      next.cookies.delete(REFRESH_COOKIE);
      return next;
    }
  }

  if (!cookies.has(ACCESS_COOKIE) && !cookies.has(GUEST_COOKIE)) {
    const guest = guestCookie(crypto.randomUUID());
    cookies.set(guest.name, guest.value);
    const next = NextResponse.next({ request });
    next.cookies.set(guest);
    return next;
  }
  return NextResponse.next();
}

export const config = {
  matcher: ["/((?!_next/|products/.*\\.webp|.*\\.(?:webp|svg|ico|png)$).*)"],
};
