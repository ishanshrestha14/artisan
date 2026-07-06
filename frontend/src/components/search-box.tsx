"use client";

import { useState } from "react";
import { useRouter } from "next/navigation";
import { Search } from "lucide-react";
import { productsHref } from "@/lib/urls";

export function SearchBox({
  initialQuery,
  category,
}: {
  initialQuery?: string;
  category?: string;
}) {
  const router = useRouter();
  const [value, setValue] = useState(initialQuery ?? "");

  return (
    <form
      role="search"
      className="relative w-full max-w-sm"
      onSubmit={(e) => {
        e.preventDefault();
        router.push(productsHref({ q: value.trim() || undefined, category }));
      }}
    >
      <Search
        className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground"
        aria-hidden
      />
      <input
        value={value}
        onChange={(e) => setValue(e.target.value)}
        placeholder="Search bakes…"
        aria-label="Search products"
        className="w-full rounded-full border border-input bg-card py-2.5 pl-10 pr-4 text-sm outline-none transition focus:ring-2 focus:ring-ring/40"
      />
    </form>
  );
}
