"use client";

export default function CatalogError({
  error,
  unstable_retry,
}: {
  error: Error & { digest?: string };
  unstable_retry: () => void;
}) {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center gap-4 px-4 py-24 text-center">
      <h1 className="font-heading text-3xl">The kitchen is offline</h1>
      <p className="text-muted-foreground">
        We couldn&apos;t reach the bakery right now. Please try again in a moment.
        {error.digest ? ` (ref: ${error.digest})` : ""}
      </p>
      <button
        onClick={() => unstable_retry()}
        className="rounded-full bg-primary px-6 py-2.5 text-sm font-medium text-primary-foreground transition hover:opacity-90"
      >
        Try again
      </button>
    </div>
  );
}
