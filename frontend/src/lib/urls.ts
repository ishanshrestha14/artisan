/** Canonical /products URL builder — the single place listing state becomes a URL. */
export function productsHref(
  params: { category?: string; q?: string; page?: number } = {},
): string {
  const search = new URLSearchParams();
  if (params.category) search.set("category", params.category);
  if (params.q) search.set("q", params.q);
  if (params.page && params.page > 0) search.set("page", String(params.page));
  const qs = search.toString();
  return qs ? `/products?${qs}` : "/products";
}
