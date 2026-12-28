import type { Metadata } from "next";
import type { ReactNode } from "react";
import { CartProvider } from "@/components/cart-provider";
import { Footer } from "@/components/footer";
import { Header } from "@/components/header";
import { currentCart, currentUser } from "@/lib/gateway";
import "./globals.css";

export const metadata: Metadata = {
  title: { default: "Meridian", template: "%s | Meridian" },
  description: "Lamps, clocks and tableware for a well-used home.",
};

export default async function RootLayout({ children }: { children: ReactNode }) {
  const [user, cart] = await Promise.all([currentUser(), currentCart()]);
  return (
    <html lang="en">
      <body className="flex min-h-dvh flex-col">
        <CartProvider initial={cart}>
          <Header user={user} />
          <main className="flex-1">{children}</main>
          <Footer />
        </CartProvider>
      </body>
    </html>
  );
}
