import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { LocalTime } from "@/components/local-time";
import { Logo } from "@/components/logo";
import { PrintButton } from "@/components/print-button";
import { Totals } from "@/components/totals";
import { money } from "@/lib/format";
import { get, requireUser } from "@/lib/gateway";
import type { Order } from "@/lib/types";

export const metadata: Metadata = { title: "Invoice" };

export default async function InvoicePage({ params }: PageProps<"/orders/[id]/invoice">) {
  const { id } = await params;
  await requireUser(`/orders/${id}/invoice`);
  const order = await get<Order>(`/api/orders/${encodeURIComponent(id)}`);
  if (!order.invoice) notFound();
  const { address, invoice } = order;

  return (
    <div className="page max-w-3xl pt-10 sm:pt-14">
      <div className="no-print mb-8 flex items-center justify-between gap-4">
        <Link href={`/orders/${order.id}`} className="link">
          Back to the order
        </Link>
        <PrintButton />
      </div>
      <article className="rounded-lg border border-line p-6 sm:p-10 print:border-0 print:p-0">
        <div className="flex flex-wrap items-start justify-between gap-6">
          <Logo />
          <div className="sm:text-right">
            <h1 className="text-3xl">Invoice {invoice.number}</h1>
            <p className="mt-1 text-muted">
              Issued <LocalTime at={invoice.issuedAt} dateOnly />, order {order.number}
            </p>
          </div>
        </div>
        <div className="mt-10 grid gap-6 sm:grid-cols-2">
          <address className="not-italic">
            <span className="mb-1 block text-muted">Billed to</span>
            {address.name}
            <br />
            {address.line1}
            {address.line2 && `, ${address.line2}`}
            <br />
            {address.postcode} {address.city}
            <br />
            {address.country}
          </address>
          <p>
            <span className="mb-1 block text-muted">Paid with</span>
            {invoice.card}
            <br />
            <span className="break-all text-sm">{invoice.paymentReference}</span>
          </p>
        </div>
        <table className="mt-10 w-full tabular-nums">
          <thead>
            <tr className="border-b border-ink text-left">
              <th className="pb-2 font-medium">Item</th>
              <th className="pb-2 text-right font-medium">Qty</th>
              <th className="pb-2 text-right font-medium">Price</th>
              <th className="pb-2 text-right font-medium">Amount</th>
            </tr>
          </thead>
          <tbody>
            {order.lines.map((line) => (
              <tr key={line.productId} className="border-b border-line">
                <td className="py-3">{line.name}</td>
                <td className="py-3 text-right">{line.quantity}</td>
                <td className="py-3 text-right">{money(line.unitPriceCents, order.currency)}</td>
                <td className="py-3 text-right">{money(line.unitPriceCents * line.quantity, order.currency)}</td>
              </tr>
            ))}
          </tbody>
        </table>
        <div className="ml-auto mt-6 max-w-64">
          <Totals subtotal={order.subtotalCents} shipping={order.shippingCents} currency={order.currency} />
        </div>
      </article>
    </div>
  );
}
