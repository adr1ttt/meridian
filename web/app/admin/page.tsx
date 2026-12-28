import Link from "next/link";
import { LocalTime } from "@/components/local-time";
import { StatusBadge } from "@/components/status-badge";
import { money } from "@/lib/format";
import { get } from "@/lib/gateway";
import type { OrderStatus, OrderSummary, OrderTotals } from "@/lib/types";

export default async function AdminOrdersPage() {
  const { totals, latest } = await get<{ totals: OrderTotals[]; latest: OrderSummary[] }>("/api/orders/overview");
  const sum = (statuses: OrderStatus[], field: "orders" | "totalCents") =>
    totals.filter((row) => statuses.includes(row.status)).reduce((total, row) => total + row[field], 0);
  const open: OrderStatus[] = ["PENDING", "STOCK_RESERVED", "AWAITING_PAYMENT", "CANCELLING"];

  return (
    <>
      <h1 className="mt-8 text-4xl">Orders</h1>
      <dl className="mt-6 grid grid-cols-2 gap-x-8 gap-y-6 lg:grid-cols-4">
        {[
          ["Paid", money(sum(["CONFIRMED"], "totalCents"))],
          ["Confirmed orders", sum(["CONFIRMED"], "orders").toLocaleString("en-US")],
          ["Open orders", sum(open, "orders").toLocaleString("en-US")],
          ["Cancelled orders", sum(["CANCELLED"], "orders").toLocaleString("en-US")],
        ].map(([label, value]) => (
          <div key={label}>
            <dt className="text-muted">{label}</dt>
            <dd className="mt-1 font-display text-3xl font-semibold tracking-tight">{value}</dd>
          </div>
        ))}
      </dl>
      {latest.length === 0 ? (
        <p className="mt-10 rounded-lg bg-wash px-6 py-12 text-center">No orders yet.</p>
      ) : (
        <div className="-mx-5 mt-10 overflow-x-auto px-5 sm:mx-0 sm:px-0">
          <table className="w-full min-w-xl tabular-nums">
            <thead>
              <tr className="border-b border-ink text-left">
                <th className="pb-2.5 font-medium">Order</th>
                <th className="pb-2.5 font-medium">Placed</th>
                <th className="pb-2.5 font-medium">Customer</th>
                <th className="pb-2.5 font-medium">Status</th>
                <th className="pb-2.5 text-right font-medium">Total</th>
              </tr>
            </thead>
            <tbody>
              {latest.map((order) => (
                <tr key={order.id} className="border-b border-line">
                  <td className="py-3">
                    <Link href={`/orders/${order.id}`} className="link">
                      {order.number}
                    </Link>
                  </td>
                  <td className="py-3">
                    <LocalTime at={order.createdAt} />
                  </td>
                  <td className="py-3">{order.customerName}</td>
                  <td className="py-3">
                    <StatusBadge status={order.status} />
                  </td>
                  <td className="py-3 text-right">{money(order.totalCents, order.currency)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </>
  );
}
