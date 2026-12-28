"use client";

import { Bell } from "lucide-react";
import Link from "next/link";
import { usePathname } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { api } from "@/lib/api";
import type { Notification } from "@/lib/types";
import { LocalTime } from "./local-time";
import { Popover } from "./popover";

const POLL_MS = 20_000;

export function NotificationBell({ className }: { className: string }) {
  const [items, setItems] = useState<Notification[]>([]);
  const pathname = usePathname();
  const unread = items.filter((item) => !item.readAt).length;

  const load = useCallback(async () => {
    try {
      setItems(await api<Notification[]>("/notifications"));
    } catch {
      // The bell is optional. Keep showing what we had.
    }
  }, []);

  useEffect(() => {
    void load();
    const timer = setInterval(() => {
      if (!document.hidden) void load();
    }, POLL_MS);
    return () => clearInterval(timer);
  }, [load, pathname]);

  async function markRead() {
    if (unread === 0) return;
    await api("/notifications/read", { method: "POST", body: {} }).catch(() => {});
    setTimeout(load, 1500);
  }

  return (
    <Popover
      label={unread > 0 ? `Notifications, ${unread} unread` : "Notifications"}
      className={className}
      onOpen={markRead}
      trigger={
        <>
          <Bell className="size-5" aria-hidden />
          {unread > 0 && <span className="absolute right-2.5 top-2.5 size-2.5 rounded-full bg-clay ring-2 ring-white" />}
        </>
      }
    >
      <p className="border-b border-line px-5 py-4 font-medium">Notifications</p>
      {items.length === 0 ? (
        <p className="px-5 py-6 text-muted">Order updates will show up here.</p>
      ) : (
        <ul className="max-h-96 divide-y divide-line overflow-y-auto">
          {items.map((item) => (
            <li key={item.id}>
              <Link href={`/orders/${item.orderId}`} className="block px-5 py-3.5 hover:bg-wash">
                <span className={item.readAt ? "" : "font-semibold"}>{item.title}</span>
                <span className="mt-0.5 block text-sm text-muted">{item.body}</span>
                <LocalTime at={item.createdAt} className="mt-1 block text-sm text-muted" />
              </Link>
            </li>
          ))}
        </ul>
      )}
    </Popover>
  );
}
