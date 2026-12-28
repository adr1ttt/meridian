/** Only paths on this site, so a crafted link cannot send someone elsewhere after signing in. */
export function safeNext(value: string | string[] | undefined) {
  if (typeof value !== "string") return "/";
  try {
    const base = "http://localhost";
    const url = new URL(value, base);
    const path = url.pathname + url.search;
    // "/.//elsewhere.com" is on this site, but its path comes out as "//elsewhere.com", which is not.
    return url.origin === base && value.startsWith("/") && !path.startsWith("//") ? path : "/";
  } catch {
    return "/";
  }
}
