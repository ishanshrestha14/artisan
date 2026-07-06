import Link from "next/link";

export default function ProductNotFound() {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center gap-4 px-4 py-24 text-center">
      <h1 className="font-heading text-3xl">That bake has left the oven</h1>
      <p className="text-muted-foreground">
        We couldn&apos;t find this product — it may have been retired from the menu.
      </p>
      <Link
        href="/products"
        className="rounded-full bg-primary px-6 py-2.5 text-sm font-medium text-primary-foreground transition hover:opacity-90"
      >
        Browse all products
      </Link>
    </div>
  );
}
