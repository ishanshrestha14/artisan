import Link from "next/link";
import type { Category } from "@/lib/types";
import { productsHref } from "@/lib/urls";
import { cn } from "@/lib/utils";

export function CategoryChips({
  categories,
  current,
  q,
}: {
  categories: Category[];
  current?: string;
  q?: string;
}) {
  const chip = (label: string, category?: string, isActive?: boolean) => (
    <Link
      key={label}
      href={productsHref({ category, q })}
      className={cn(
        "rounded-full border px-4 py-1.5 text-sm font-medium transition",
        isActive
          ? "border-primary bg-primary text-primary-foreground"
          : "border-border/70 bg-card text-muted-foreground hover:border-primary/50 hover:text-foreground",
      )}
    >
      {label}
    </Link>
  );

  return (
    <div className="flex flex-wrap gap-2">
      {chip("All", undefined, !current)}
      {categories.map((c) => chip(c.name, c.slug, current === c.slug))}
    </div>
  );
}
