import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import { identity } from "@/lib/gateway";
import { sameOrigin } from "@/lib/origin";
import {
  ACCESS_COOKIE,
  GATEWAY_URL,
  GUEST_COOKIE,
  REFRESH_COOKIE,
  accessCookie,
  refreshCookie,
} from "@/lib/session";
import type { Tokens, User } from "@/lib/types";

async function call(path: string, body: unknown, extra: Record<string, string> = {}) {
  const { "X-Forwarded-For": address } = await identity();
  return fetch(GATEWAY_URL + path, {
    method: "POST",
    headers: { "Content-Type": "application/json", "X-Forwarded-For": address, ...extra },
    body: JSON.stringify(body),
  });
}

/** Signs in, or registers when a name is given. The tokens stay in httpOnly cookies, out of reach of page scripts. */
export async function POST(request: NextRequest) {
  if (!sameOrigin(request)) return NextResponse.json({ detail: "Cross-site request refused" }, { status: 403 });
  const credentials = await request.json();
  let response: Response;
  try {
    response = await call("name" in credentials ? "/api/auth/register" : "/api/auth/login", credentials);
  } catch {
    return NextResponse.json({ detail: "The store is not responding. Try again shortly." }, { status: 502 });
  }
  if (response.status === 429) {
    return NextResponse.json({ detail: "Too many tries. Wait a few seconds and try again." }, { status: 429 });
  }
  if (!response.ok) {
    return new NextResponse(await response.text(), {
      status: response.status,
      headers: { "Content-Type": "application/json" },
    });
  }

  const session: { user: User; tokens: Tokens } = await response.json();
  const jar = await cookies();
  const guest = jar.get(GUEST_COOKIE)?.value;
  jar.set(accessCookie(session.tokens));
  jar.set(refreshCookie(session.tokens));
  if (guest) {
    const merged = await call("/api/cart/merge", {}, {
      Authorization: `Bearer ${session.tokens.accessToken}`,
      "X-Guest-Id": guest,
    }).catch(() => null);
    if (merged?.ok) jar.delete(GUEST_COOKIE);
  }
  return NextResponse.json(session.user);
}

export async function DELETE(request: NextRequest) {
  if (!sameOrigin(request)) return NextResponse.json({ detail: "Cross-site request refused" }, { status: 403 });
  const jar = await cookies();
  const refreshToken = jar.get(REFRESH_COOKIE)?.value;
  if (refreshToken) await call("/api/auth/logout", { refreshToken }).catch(() => null);
  jar.delete(ACCESS_COOKIE);
  jar.delete(REFRESH_COOKIE);
  return new NextResponse(null, { status: 204 });
}
