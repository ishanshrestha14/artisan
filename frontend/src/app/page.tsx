import Link from "next/link";
import { ApiUnavailableError, getCategories, getProducts } from "@/lib/api";
import { ApiOffline } from "@/components/api-offline";
import { CategoryTile } from "@/components/category-tile";
import { ProductCard } from "@/components/product-card";
import type { Category, PagedResponse, ProductSummary } from "@/lib/types";

export const dynamic = "force-dynamic";

export default async function HomePage() {
  let categories: Category[];
  let featured: PagedResponse<ProductSummary>;
  try {
    [categories, featured] = await Promise.all([
      getCategories(),
      getProducts({ size: 4 }),
    ]);
  } catch (err) {
    if (err instanceof ApiUnavailableError) return <ApiOffline retryHref="/" />;
    throw err;
  }

  return (
    <div className="mx-auto max-w-6xl px-4 sm:px-6">
      <section className="flex flex-col items-start gap-6 py-16 sm:py-24">
        <p className="rounded-full bg-secondary px-4 py-1.5 text-xs font-semibold uppercase tracking-widest text-secondary-foreground">
          Baked fresh every morning
        </p>
        <h1 className="max-w-2xl font-heading text-5xl font-semibold leading-[1.05] sm:text-6xl">
          Bread worth waking up for.
        </h1>
        <p className="max-w-xl text-lg leading-relaxed text-muted-foreground">
          Naturally leavened loaves, laminated pastries, and celebration cakes —
          handcrafted in small batches and out of the oven by 7 a.m.
        </p>
        <Link
          href="/products"
          className="rounded-full bg-primary px-7 py-3 text-sm font-medium text-primary-foreground transition hover:opacity-90"
        >
          Browse the catalog
        </Link>
      </section>

      {categories.length > 0 && (
        <section className="pb-16">
          <h2 className="mb-6 font-heading text-3xl font-semibold">Shop by category</h2>
          <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
            {categories.map((c) => (
              <CategoryTile key={c.id} category={c} />
            ))}
          </div>
        </section>
      )}

      {featured.content.length > 0 && (
        <section className="pb-20">
          <div className="mb-6 flex items-baseline justify-between">
            <h2 className="font-heading text-3xl font-semibold">From the oven</h2>
            <Link
              href="/products"
              className="text-sm font-medium text-accent underline-offset-4 hover:underline"
            >
              View all
            </Link>
          </div>
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {featured.content.map((p) => (
              <ProductCard key={p.id} product={p} />
            ))}
          </div>
        </section>
      )}
    </div>
  );
}
