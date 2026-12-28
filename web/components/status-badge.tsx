import { statusLabel } from "@/lib/format";
import type { OrderStatus } from "@/lib/types";

const colour: Record<OrderStatus, string> = {
  PENDING: "bg-wash",
  STOCK_RESERVED: "bg-wash",
  AWAITING_PAYMENT: "bg-ochre",
  CONFIRMED: "bg-pine text-white",
  CANCELLING: "bg-wash",
  CANCELLED: "bg-wash text-muted",
};

export function StatusBadge({ status }: { status: OrderStatus }) {
  return (
    <span className={`whitespace-nowrap rounded-full px-3 py-1 text-sm font-medium ${colour[status]}`}>
      {statusLabel[status]}
    </span>
  );
}
