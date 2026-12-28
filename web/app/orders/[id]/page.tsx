import type { Metadata } from "next";
import { OrderView } from "@/components/order-view";
import { get, requireUser } from "@/lib/gateway";
import type { Order } from "@/lib/types";

export const metadata: Metadata = { title: "Order" };

export default async function OrderPage({ params }: PageProps<"/orders/[id]">) {
  const { id } = await params;
  const user = await requireUser(`/orders/${id}`);
  const order = await get<Order>(`/api/orders/${encodeURIComponent(id)}`);
  return (
    <div className="page pt-10 sm:pt-14">
      <OrderView initial={order} canPay={order.customerEmail === user.email} />
    </div>
  );
}
