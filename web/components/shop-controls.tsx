"use client";

import { Search } from "lucide-react";
import Form from "next/form";

export function ShopControls({ q, category, sort }: { q: string; category: string; sort: string }) {
  return (
    <Form action="/shop" className="flex w-full gap-2 sm:w-auto">
      {category && <input type="hidden" name="category" value={category} />}
      <label className="relative flex-1 md:hidden">
        <span className="sr-only">Search products</span>
        <Search className="absolute left-4 top-3.5 size-4 text-muted" aria-hidden />
        <input name="q" type="search" defaultValue={q} placeholder="Search" className="field h-11 rounded-full pl-10" />
      </label>
      <label>
        <span className="sr-only">Sort by</span>
        <select
          name="sort"
          defaultValue={sort}
          onChange={(event) => event.currentTarget.form?.requestSubmit()}
          className="field h-11 w-auto rounded-full"
        >
          <option value="NEWEST">Newest first</option>
          <option value="PRICE_ASC">Price, low to high</option>
          <option value="PRICE_DESC">Price, high to low</option>
          <option value="NAME">Name</option>
        </select>
      </label>
    </Form>
  );
}
