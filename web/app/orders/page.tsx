import type { Metadata } from "next";
import Image from "next/image";
import Link from "next/link";
import { LocalTime } from "@/components/local-time";
import { StatusBadge } from "@/components/status-badge";
import { money } from "@/lib/format";
import { get, requireUser } from "@/lib/gateway";
import type { OrderSummary } from "@/lib/types";

export const metadata: Metadata = { title: "Your orders" };

export default async function OrdersPage() {
  await requireUser("/orders");
  const orders = await get<OrderSummary[]>("/api/orders");
  return (
    <div className="page max-w-4xl pt-10 sm:pt-14">
      <h1 className="text-4xl sm:text-5xl">Your orders</h1>
      {orders.length === 0 ? (
        <div className="mt-8 rounded-lg bg-wash px-6 py-16 text-center">
          <p className="text-lg">You have not ordered anything yet.</p>
          <Link href="/shop" className="button mt-6">
            Go to the shop
          </Link>
        </div>
      ) : (
        <ul className="mt-8 divide-y divide-line border-y border-line">
          {orders.map((order) => (
            <li key={order.id}>
              <Link href={`/orders/${order.id}`} className="group flex items-center gap-4 py-4 sm:gap-6">
                <span className="relative h-24 w-19 shrink-0 overflow-hidden rounded-lg bg-wash">
                  <Image src={order.image} alt="" fill sizes="5rem" className="object-cover" />
                </span>
                <span className="min-w-0 flex-1">
                  <span className="block font-display text-xl font-semibold tracking-tight group-hover:underline">
                    {order.number}
                  </span>
                  <span className="block text-muted">
                    <LocalTime at={order.createdAt} dateOnly />, {" "}
                    <span className="whitespace-nowrap">
                      {order.items} {order.items === 1 ? "item" : "items"}
                    </span>
                  </span>
                </span>
                <span className="flex flex-col items-end gap-1.5 sm:flex-row-reverse sm:items-center sm:gap-8">
                  <span className="tabular-nums sm:w-20 sm:text-right">{money(order.totalCents, order.currency)}</span>
                  <StatusBadge status={order.status} />
                </span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
