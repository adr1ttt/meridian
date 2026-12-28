import Link from "next/link";
import { Logo } from "./logo";

export function Footer() {
  return (
    <footer className="no-print mt-24 bg-pine text-white">
      <div className="page flex flex-wrap items-end justify-between gap-x-16 gap-y-10 py-14">
        <div>
          <Logo />
          <p className="mt-3 max-w-xs text-white/75">
            A demo store. Nothing here ships, and only test cards work at checkout.
          </p>
        </div>
        <nav className="flex flex-wrap gap-x-8 gap-y-3">
          {[
            ["Shop", "/shop"],
            ["Lighting", "/shop?category=lighting"],
            ["Time", "/shop?category=time"],
            ["Desk", "/shop?category=desk"],
            ["Table", "/shop?category=table"],
            ["Home", "/shop?category=home"],
            ["Your orders", "/orders"],
          ].map(([label, href]) => (
            <Link key={label} href={href} className="underline-offset-4 hover:underline">
              {label}
            </Link>
          ))}
        </nav>
      </div>
    </footer>
  );
}
