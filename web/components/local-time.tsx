"use client";

/** The server does not know the visitor's time zone, so the browser's version wins. */
export function LocalTime({ at, dateOnly, className }: { at: string; dateOnly?: boolean; className?: string }) {
  const text = new Intl.DateTimeFormat("en-GB", {
    day: "numeric",
    month: "short",
    ...(dateOnly ? { year: "numeric" } : { hour: "2-digit", minute: "2-digit" }),
  }).format(new Date(at));
  return (
    <time dateTime={at} className={className} suppressHydrationWarning>
      {text}
    </time>
  );
}
