export type Product = {
  id: string;
  slug: string;
  name: string;
  category: string;
  summary: string;
  description: string;
  material: string;
  dimensions: string;
  priceCents: number;
  image: string;
  featured: boolean;
  active: boolean;
};

export type ProductPage = { items: Product[]; page: number; size: number; total: number };
export type Category = { slug: string; name: string; products: number };
export type Availability = { productId: string; available: number };
export type StockLevel = { productId: string; onHand: number; reserved: number; available: number };

export type User = { id: string; email: string; name: string; role: "CUSTOMER" | "ADMIN" };
export type Tokens = { accessToken: string; refreshToken: string; expiresIn: number };

export type CartItem = { productId: string; quantity: number };

export type OrderStatus =
  | "PENDING"
  | "STOCK_RESERVED"
  | "AWAITING_PAYMENT"
  | "CONFIRMED"
  | "CANCELLING"
  | "CANCELLED";

export type CancelReason = "OUT_OF_STOCK" | "PAYMENT_FAILED" | "HOLD_EXPIRED" | "CUSTOMER_REQUEST";

export type Address = {
  name: string;
  line1: string;
  line2?: string | null;
  city: string;
  postcode: string;
  country: string;
};

export type Order = {
  id: string;
  number: string;
  status: OrderStatus;
  cancelReason: CancelReason | null;
  currency: string;
  subtotalCents: number;
  shippingCents: number;
  totalCents: number;
  customerName: string;
  customerEmail: string;
  address: Address;
  lines: { productId: string; slug: string; name: string; image: string; unitPriceCents: number; quantity: number }[];
  history: { step: string; at: string }[];
  invoice: { number: string; paymentReference: string; card: string; issuedAt: string } | null;
  holdExpiresAt: string | null;
  createdAt: string;
};

export type OrderSummary = {
  id: string;
  number: string;
  status: OrderStatus;
  customerName: string;
  totalCents: number;
  currency: string;
  items: number;
  image: string;
  createdAt: string;
};

export type OrderTotals = { status: OrderStatus; orders: number; totalCents: number };

export type PaymentAttempt = {
  id: string;
  card: string;
  status: "PROCESSING" | "SUCCEEDED" | "DECLINED";
  declineReason: string | null;
  reference: string | null;
};

export type Payment = {
  status: "OPEN" | "PROCESSING" | "SUCCEEDED" | "FAILED" | "CANCELLED";
  attemptsLeft: number;
  attempts: PaymentAttempt[];
};

export type Notification = {
  id: string;
  orderId: string;
  title: string;
  body: string;
  readAt: string | null;
  createdAt: string;
};

export type Problem = { code?: string; detail?: string; fields?: Record<string, string> };
