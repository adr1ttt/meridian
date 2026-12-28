import type { Tokens } from "./types";

export const ACCESS_COOKIE = "meridian_access";
export const REFRESH_COOKIE = "meridian_refresh";
export const GUEST_COOKIE = "meridian_guest";

export const GATEWAY_URL = process.env.GATEWAY_URL ?? "http://localhost:8080";

const DAY = 24 * 60 * 60;

const base = {
  httpOnly: true,
  sameSite: "lax" as const,
  secure: process.env.NODE_ENV === "production" && process.env.INSECURE_COOKIES !== "true",
  path: "/",
};

export function accessCookie(tokens: Tokens) {
  // The cookie disappears shortly before the token expires, so a missing cookie means "refresh now".
  return { ...base, name: ACCESS_COOKIE, value: tokens.accessToken, maxAge: tokens.expiresIn - 30 };
}

export function refreshCookie(tokens: Tokens) {
  return { ...base, name: REFRESH_COOKIE, value: tokens.refreshToken, maxAge: 14 * DAY };
}

export function guestCookie(id: string) {
  return { ...base, name: GUEST_COOKIE, value: id, maxAge: 7 * DAY };
}
