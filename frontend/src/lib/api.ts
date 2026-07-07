import type {
  Category,
  PagedResponse,
  ProductDetail,
  ProductSummary,
} from "@/lib/types";

// All catalog pages are force-dynamic, so every fetch here is effectively
// no-store; per-fetch cache options were removed as dead config. Fetch/Redis
// caching is revisited in the deployment/caching phase.
const BASE_URL = process.env.BACKEND_URL ?? "http://localhost:8080";

export class ApiUnavailableError extends Error {
  constructor(path: string, cause?: unknown) {
    super(`Catalog API unavailable: ${path}`);
    this.name = "ApiUnavailableError";
    this.cause = cause;
  }
}

/** Returns the parsed body, or null on HTTP 404. Throws ApiUnavailableError otherwise. */
async function fetchJson<T>(path: string, init?: RequestInit): Promise<T | null> {
  let res: Response;
  try {
    res = await fetch(`${BASE_URL}${path}`, init);
  } catch (cause) {
    throw new ApiUnavailableError(path, cause);
  }
  if (res.status === 404) return null;
  if (!res.ok) throw new ApiUnavailableError(path);
  return (await res.json()) as T;
}

export async function getCategories(): Promise<Category[]> {
  const page = await fetchJson<PagedResponse<Category>>(
    "/api/v1/categories?size=50&sort=name,asc",
  );
  return page?.content ?? [];
}

export async function getProducts(
  params: { category?: string; q?: string; page?: number; size?: number } = {},
): Promise<PagedResponse<ProductSummary>> {
  const search = new URLSearchParams();
  if (params.category) search.set("categorySlug", params.category);
  if (params.q) search.set("q", params.q);
  search.set("page", String(params.page ?? 0));
  search.set("size", String(params.size ?? 12));
  const page = await fetchJson<PagedResponse<ProductSummary>>(
    `/api/v1/products?${search.toString()}`,
  );
  if (page === null) throw new ApiUnavailableError("/api/v1/products");
  return page;
}

export async function getProduct(slug: string): Promise<ProductDetail | null> {
  return fetchJson<ProductDetail>(
    `/api/v1/products/${encodeURIComponent(slug)}`,
  );
}
