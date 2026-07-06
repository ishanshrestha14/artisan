/**
 * Branded fallback rendered server-side when the catalog API is unreachable.
 * An expected-error UI per Next 16 guidance — uncaught-exception cases still
 * fall through to app/error.tsx.
 */
export function ApiOffline({ retryHref }: { retryHref: string }) {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center gap-4 px-4 py-24 text-center">
      <h1 className="font-heading text-3xl">The kitchen is offline</h1>
      <p className="text-muted-foreground">
        We couldn&apos;t reach the bakery right now. Please try again in a
        moment.
      </p>
      {/* Plain anchor: retry must be a full reload, not a client transition. */}
      <a
        href={retryHref}
        className="rounded-full bg-primary px-6 py-2.5 text-sm font-medium text-primary-foreground transition hover:opacity-90"
      >
        Try again
      </a>
    </div>
  );
}
