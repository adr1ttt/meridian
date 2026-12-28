"use client";

import { UserRound } from "lucide-react";
import Link from "next/link";
import type { User } from "@/lib/types";
import { Popover } from "./popover";

export function AccountMenu({ user, className }: { user: User; className: string }) {
  async function signOut() {
    await fetch("/api/session", { method: "DELETE" });
    // A full page load, so nothing of the old account stays in memory.
    window.location.assign("/");
  }

  const item = "block w-full px-5 py-3 text-left hover:bg-wash";
  return (
    <Popover label="Account" className={className} trigger={<UserRound className="size-5" aria-hidden />}>
      <div className="border-b border-line px-5 py-4">
        <p className="font-medium">{user.name}</p>
        <p className="truncate text-sm text-muted">{user.email}</p>
      </div>
      <Link href="/orders" className={item}>
        Your orders
      </Link>
      {user.role === "ADMIN" && (
        <Link href="/admin" className={item}>
          Admin
        </Link>
      )}
      <button type="button" onClick={signOut} className={item}>
        Sign out
      </button>
    </Popover>
  );
}
