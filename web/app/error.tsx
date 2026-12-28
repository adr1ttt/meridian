"use client";

export default function ErrorPage() {
  return (
    <div className="page pt-20 text-center">
      <h1 className="text-4xl">The store is not responding</h1>
      <p className="mt-3 text-lg text-muted">Part of it may be restarting. Your cart and orders are safe.</p>
      <button type="button" className="button mt-7" onClick={() => window.location.reload()}>
        Try again
      </button>
    </div>
  );
}
