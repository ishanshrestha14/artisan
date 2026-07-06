import Link from "next/link";
import { productsHref } from "@/lib/urls";

export function Pagination({
  page,
  totalPages,
  category,
  q,
}: {
  page: number;
  totalPages: number;
  category?: string;
  q?: string;
}) {
  if (totalPages <= 1) return null;

  const linkClass =
    "rounded-full border border-border/70 bg-card px-5 py-2 text-sm font-medium transition hover:border-primary/50";
  const disabledClass =
    "rounded-full border border-border/40 px-5 py-2 text-sm font-medium text-muted-foreground/50";

  return (
    <nav aria-label="Pagination" className="flex items-center justify-center gap-4 pt-10">
      {page > 0 ? (
        <Link href={productsHref({ category, q, page: page - 1 })} className={linkClass}>
          ← Previous
        </Link>
      ) : (
        <span className={disabledClass}>← Previous</span>
      )}
      <span className="text-sm text-muted-foreground">
        Page {page + 1} of {totalPages}
      </span>
      {page < totalPages - 1 ? (
        <Link href={productsHref({ category, q, page: page + 1 })} className={linkClass}>
          Next →
        </Link>
      ) : (
        <span className={disabledClass}>Next →</span>
      )}
    </nav>
  );
}
