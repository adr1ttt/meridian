import Link from "next/link";

export default function NotFound() {
  return (
    <div className="page pt-20 text-center">
      <h1 className="text-4xl">We could not find that page</h1>
      <p className="mt-3 text-lg text-muted">It may have been moved, or the link has a typo.</p>
      <Link href="/shop" className="button mt-7">
        Go to the shop
      </Link>
    </div>
  );
}
