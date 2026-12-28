"use client";

import { Search, ShoppingBag, UserRound } from "lucide-react";
import Link from "next/link";
import type { User } from "@/lib/types";
import { AccountMenu } from "./account-menu";
import { useCart } from "./cart-provider";
import { Logo } from "./logo";
import { NotificationBell } from "./notification-bell";

const icon = "relative grid size-11 place-items-center rounded-full transition-colors hover:bg-wash";

export function Header({ user }: { user: User | null }) {
  const { count } = useCart();
  return (
    <header className="no-print sticky top-0 z-30 border-b border-line bg-white">
      <div className="page flex h-16 items-center gap-4 sm:gap-8">
        <Link href="/" aria-label="Meridian home">
          <Logo />
        </Link>
        <nav className="hidden gap-6 font-medium sm:flex">
          <Link href="/shop" className="hover:text-clay-deep">
            Shop
          </Link>
          {user?.role === "ADMIN" && (
            <Link href="/admin" className="hover:text-clay-deep">
              Admin
            </Link>
          )}
        </nav>
        <form action="/shop" role="search" className="ml-auto hidden w-64 md:block">
          <label className="flex h-10 items-center gap-2 rounded-full bg-wash px-4 focus-within:ring-2 focus-within:ring-ink">
            <Search className="size-4 text-muted" aria-hidden />
            <span className="sr-only">Search products</span>
            <input
              name="q"
              type="search"
              placeholder="Search"
              className="w-full bg-transparent outline-none placeholder:text-muted"
            />
          </label>
        </form>
        <div className="-mr-2.5 ml-auto flex items-center md:ml-0">
          <Link href="/shop" aria-label="Search the shop" className={`${icon} md:hidden`}>
            <Search className="size-5" aria-hidden />
          </Link>
          {user && <NotificationBell className={icon} />}
          {user ? (
            <AccountMenu user={user} className={icon} />
          ) : (
            <Link href="/login" aria-label="Sign in" className={icon}>
              <UserRound className="size-5" aria-hidden />
            </Link>
          )}
          <Link href="/cart" aria-label={`Cart, ${count} ${count === 1 ? "item" : "items"}`} className={icon}>
            <ShoppingBag className="size-5" aria-hidden />
            {count > 0 && (
              <span
                key={count}
                className="absolute right-0.5 top-0.5 grid h-5 min-w-5 place-items-center rounded-full bg-clay px-1 text-xs font-semibold text-white"
              >
                {count}
              </span>
            )}
          </Link>
        </div>
      </div>
    </header>
  );
}
