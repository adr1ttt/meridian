"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

export function AdminNav() {
  const pathname = usePathname();
  return (
    <nav aria-label="Admin" className="flex gap-6 border-b border-line">
      {[
        ["Orders", "/admin", pathname === "/admin"],
        ["Products", "/admin/products", pathname.startsWith("/admin/products")],
      ].map(([label, href, current]) => (
        <Link
          key={href as string}
          href={href as string}
          aria-current={current ? "page" : undefined}
          className="-mb-px border-b-2 border-transparent py-3 font-medium text-muted hover:text-ink aria-[current=page]:border-ink aria-[current=page]:text-ink"
        >
          {label}
        </Link>
      ))}
    </nav>
  );
}
