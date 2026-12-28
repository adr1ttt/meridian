"use client";

import { useState, type FormEvent } from "react";
import { api } from "@/lib/api";
import type { StockLevel } from "@/lib/types";

export function StockEditor({ productId, name, onHand }: { productId: string; name: string; onHand: number }) {
  const [saved, setSaved] = useState(onHand);
  const [value, setValue] = useState(String(onHand));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const changed = value !== String(saved);

  async function save(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError("");
    try {
      const level = await api<StockLevel>(`/inventory/${productId}`, {
        method: "PUT",
        body: { onHand: Number(value) },
      });
      setSaved(level.onHand);
      setValue(String(level.onHand));
    } catch (failure) {
      setError((failure as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <form onSubmit={save} className="flex items-center gap-2">
      <input
        aria-label={`Units of ${name} in stock`}
        type="number"
        min={0}
        required
        value={value}
        onChange={(event) => setValue(event.target.value)}
        className="field h-11 w-24 px-3"
      />
      <button
        type="submit"
        disabled={busy || !changed}
        className={`h-11 rounded-full bg-ink px-5 font-medium text-white ${changed ? "" : "invisible"}`}
      >
        Save
      </button>
      {error && <p className="max-w-44 text-sm text-danger">{error}</p>}
    </form>
  );
}
