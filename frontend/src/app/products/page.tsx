import Link from "next/link";
import type { Metadata } from "next";
import { ApiUnavailableError, getCategories, getProducts } from "@/lib/api";
import { ApiOffline } from "@/components/api-offline";
import type { Category, PagedResponse, ProductSummary } from "@/lib/types";
import { CategoryChips } from "@/components/category-chips";
import { SearchBox } from "@/components/search-box";
import { ProductCard } from "@/components/product-card";
import { Pagination } from "@/components/pagination";
import { productsHref } from "@/lib/urls";

export const dynamic = "force-dynamic";

type ProductsSearchParams = { category?: string; q?: string; page?: string };

function titleCase(slug: string): string {
  return slug
    .split("-")
    .map((w) => (w ? w[0].toUpperCase() + w.slice(1) : w))
    .join(" ");
}

export async function generateMetadata({
  searchParams,
}: {
  searchParams: Promise<ProductsSearchParams>;
}): Promise<Metadata> {
  const { category, q } = await searchParams;
  const title = q ? `Search: ${q}` : category ? titleCase(category) : "Products";
  return { title };
}

export default async function ProductsPage({
  searchParams,
}: {
  searchParams: Promise<ProductsSearchParams>;
}) {
  const params = await searchParams;
  const page = Math.max(0, Number.parseInt(params.page ?? "0", 10) || 0);

  let categories: Category[];
  let products: PagedResponse<ProductSummary>;
  try {
    [categories, products] = await Promise.all([
      getCategories(),
      getProducts({ category: params.category, q: params.q, page }),
    ]);
  } catch (err) {
    if (err instanceof ApiUnavailableError) {
      return (
        <ApiOffline
          retryHref={productsHref({ category: params.category, q: params.q, page })}
        />
      );
    }
    throw err;
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <div className="mb-8 flex flex-col gap-5 sm:flex-row sm:items-center sm:justify-between">
        <h1 className="font-heading text-4xl font-semibold">Our bakes</h1>
        <SearchBox initialQuery={params.q} category={params.category} />
      </div>

      <div className="mb-8">
        <CategoryChips categories={categories} current={params.category} q={params.q} />
      </div>

      {products.content.length === 0 ? (
        <div className="flex flex-col items-center gap-3 rounded-3xl border border-dashed border-border bg-card/50 px-6 py-20 text-center">
          <p className="font-heading text-2xl">No treats match</p>
          <p className="text-muted-foreground">
            Try another search, or browse the whole counter.
          </p>
          <Link
            href={productsHref()}
            className="mt-2 rounded-full bg-primary px-6 py-2.5 text-sm font-medium text-primary-foreground transition hover:opacity-90"
          >
            Clear filters
          </Link>
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          {products.content.map((p) => (
            <ProductCard key={p.id} product={p} />
          ))}
        </div>
      )}

      <Pagination
        page={products.page}
        totalPages={products.totalPages}
        category={params.category}
        q={params.q}
      />
    </div>
  );
}
