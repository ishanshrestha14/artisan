import Link from "next/link";
import { notFound } from "next/navigation";
import type { Metadata } from "next";
import { getProduct } from "@/lib/api";
import { ImageGallery } from "@/components/image-gallery";
import { ImageFallback } from "@/components/image-fallback";
import { formatPrice } from "@/lib/format";
import { productsHref } from "@/lib/urls";

export const dynamic = "force-dynamic";

export async function generateMetadata({
  params,
}: {
  params: Promise<{ slug: string }>;
}): Promise<Metadata> {
  const { slug } = await params;
  const product = await getProduct(slug);
  if (!product) return { title: "Not found" };
  return { title: product.name, description: product.description ?? undefined };
}

export default async function ProductDetailPage({
  params,
}: {
  params: Promise<{ slug: string }>;
}) {
  const { slug } = await params;
  const product = await getProduct(slug);
  if (!product) notFound();

  return (
    <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
      <nav aria-label="Breadcrumb" className="mb-6 text-sm text-muted-foreground">
        <ol className="flex flex-wrap items-center gap-1.5">
          <li>
            <Link href="/" className="hover:text-foreground">Home</Link>
          </li>
          <li aria-hidden>/</li>
          <li>
            <Link href={productsHref()} className="hover:text-foreground">Products</Link>
          </li>
          <li aria-hidden>/</li>
          <li>
            <Link
              href={productsHref({ category: product.category.slug })}
              className="hover:text-foreground"
            >
              {product.category.name}
            </Link>
          </li>
          <li aria-hidden>/</li>
          <li className="text-foreground">{product.name}</li>
        </ol>
      </nav>

      <div className="grid gap-10 lg:grid-cols-2">
        <div>
          {product.images.length > 0 ? (
            <ImageGallery images={product.images} productName={product.name} />
          ) : (
            <div className="relative aspect-[4/3] overflow-hidden rounded-3xl border border-border/70">
              <ImageFallback />
            </div>
          )}
        </div>

        <div className="space-y-6">
          <div className="space-y-2">
            {product.stockQuantity === 0 && (
              <span className="inline-block rounded-full bg-destructive/10 px-3 py-1 text-xs font-semibold text-destructive">
                Sold out today
              </span>
            )}
            <h1 className="font-heading text-4xl leading-tight">{product.name}</h1>
            <p className="text-2xl font-semibold text-accent">
              {formatPrice(product.price, product.currency)}
            </p>
          </div>

          {product.description && (
            <p className="leading-relaxed text-muted-foreground">{product.description}</p>
          )}

          {product.ingredients && (
            <section>
              <h2 className="mb-1 font-heading text-lg">Ingredients</h2>
              <p className="text-sm text-muted-foreground">{product.ingredients}</p>
            </section>
          )}

          {product.allergens && (
            <section className="rounded-2xl border border-accent/40 bg-accent/10 p-4">
              <h2 className="mb-1 font-heading text-lg">Allergens</h2>
              <p className="text-sm">{product.allergens}</p>
            </section>
          )}
        </div>
      </div>
    </div>
  );
}
