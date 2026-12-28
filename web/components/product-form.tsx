"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { ApiError, api } from "@/lib/api";
import type { Category, Product } from "@/lib/types";
import { TextField } from "./text-field";

export function ProductForm({ product, categories }: { product?: Product; categories: Category[] }) {
  const router = useRouter();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [fields, setFields] = useState<Record<string, string>>({});

  async function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = new FormData(event.currentTarget);
    const text = (name: string) => String(form.get(name) ?? "").trim();
    const body = {
      slug: text("slug"),
      name: text("name"),
      category: text("category"),
      summary: text("summary"),
      description: text("description"),
      material: text("material"),
      dimensions: text("dimensions"),
      image: text("image"),
      priceCents: Math.round(Number(text("price")) * 100),
      featured: form.has("featured"),
      active: form.has("active"),
    };
    setSaving(true);
    setError("");
    setFields({});
    try {
      await api(product ? `/products/${product.id}` : "/products", { method: product ? "PUT" : "POST", body });
      router.push("/admin/products");
      router.refresh();
    } catch (failure) {
      setSaving(false);
      setFields((failure instanceof ApiError && failure.problem.fields) || {});
      setError((failure as Error).message);
    }
  }

  return (
    <form onSubmit={save} className="mt-8 max-w-3xl">
      <fieldset disabled={saving} className="grid gap-5 sm:grid-cols-2">
        <TextField label="Name" name="name" defaultValue={product?.name} error={fields.name} />
        <TextField label="Address in the shop" name="slug" defaultValue={product?.slug} placeholder="dome-lamp" error={fields.slug} />
        <div>
          <label htmlFor="category" className="mb-1.5 block font-medium">
            Category
          </label>
          <select id="category" name="category" defaultValue={product?.category} className="field">
            {categories.map((category) => (
              <option key={category.slug} value={category.slug}>
                {category.name}
              </option>
            ))}
          </select>
        </div>
        <TextField
          label="Price in dollars"
          name="price"
          type="number"
          step="0.01"
          min="0.01"
          defaultValue={product && (product.priceCents / 100).toFixed(2)}
          error={fields.priceCents}
        />
        <div className="sm:col-span-2">
          <TextField label="One-line summary" name="summary" maxLength={160} defaultValue={product?.summary} error={fields.summary} />
        </div>
        <div className="sm:col-span-2">
          <label htmlFor="description" className="mb-1.5 block font-medium">
            Description
          </label>
          <textarea
            id="description"
            name="description"
            required
            rows={4}
            maxLength={2000}
            defaultValue={product?.description}
            className="field h-auto py-3"
          />
        </div>
        <TextField label="Material" name="material" defaultValue={product?.material} error={fields.material} />
        <TextField label="Size" name="dimensions" defaultValue={product?.dimensions} error={fields.dimensions} />
        <div className="sm:col-span-2">
          <TextField
            label="Image path"
            name="image"
            defaultValue={product?.image ?? "/products/placeholder.webp"}
            error={fields.image}
          />
        </div>
        <label className="flex items-center gap-3">
          <input type="checkbox" name="active" defaultChecked={product?.active ?? true} className="size-5 accent-ink" />
          Show in the shop
        </label>
        <label className="flex items-center gap-3">
          <input type="checkbox" name="featured" defaultChecked={product?.featured} className="size-5 accent-ink" />
          Feature on the home page
        </label>
      </fieldset>
      <p role="alert" className="mt-5 text-danger empty:hidden">
        {error}
      </p>
      <button type="submit" className="button mt-7" disabled={saving}>
        {saving ? "Saving…" : "Save product"}
      </button>
    </form>
  );
}
