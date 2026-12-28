import type { OrderStatus } from "./types";

export const FREE_SHIPPING_FROM_CENTS = 15000;
export const SHIPPING_CENTS = 900;

export function money(cents: number, currency = "USD") {
  return new Intl.NumberFormat("en-US", {
    style: "currency",
    currency,
    minimumFractionDigits: cents % 100 === 0 ? 0 : 2,
  }).format(cents / 100);
}

export const statusLabel: Record<OrderStatus, string> = {
  PENDING: "Checking stock",
  STOCK_RESERVED: "Reserved",
  AWAITING_PAYMENT: "Waiting for payment",
  CONFIRMED: "Confirmed",
  CANCELLING: "Cancelling",
  CANCELLED: "Cancelled",
};
