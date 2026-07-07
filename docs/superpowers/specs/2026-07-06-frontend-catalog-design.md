# Frontend Catalog Phase — Design Spec

**Date:** 2026-07-06
**Status:** Approved by user (brainstorming session 2026-07-06)

## Goal

Build the customer-facing catalog storefront in the existing Next.js app: a home page,
a product listing with filtering/search/pagination, and a product detail page — all
rendered server-side against the shipped public catalog API. Plus a dev seed script so
there is real data to develop and demo against.

## Scope

**In scope:**
- Shared shell: navbar (logo, Products link, search entry point) + footer
- `/` home: hero, category tiles, featured products
- `/products` listing: responsive grid, category filter chips, search, pagination —
  all driven by URL search params
- `/products/[slug]` detail: image gallery, price, description, ingredients, allergens,
  category breadcrumb, 404 handling
- Typed API client + TypeScript mirrors of the backend DTOs
- Warm-artisan design tokens (Tailwind v4 `@theme`) + per-page SEO metadata
- `backend/scripts/seed-dev.sh` — idempotent dev seed via the real admin API

**Out of scope (later phases):** cart/checkout, auth UI (login/register pages), account
dashboard, admin UI, custom-cake builder, reviews, Playwright/Vitest test infra,
Redis caching, i18n.

## Stack reality (overrides stale docs)

The frontend stub is **Next.js 16.2.9 (App Router), React 19, TypeScript strict,
Tailwind CSS v4, shadcn (base-nova style, Base UI primitives, lucide icons)**.
`components.json` is configured; no components have been added yet. Aliases:
`@/components`, `@/lib`, `@/components/ui`. Docs that say "Next.js 14" are out of date;
follow the installed versions.

## Architecture (chosen: server components + direct fetch)

- All pages are **React Server Components** fetching the Spring API directly.
- **`src/lib/api.ts`** — the only place that talks to the backend. Server-only module
  reading `BACKEND_URL` env (default `http://localhost:8080`). Functions:
  - `getCategories(): Promise<Category[]>` — GET `/api/v1/categories?size=50`, unwraps
    `PagedResponse.content`; uncached (pages are force-dynamic; caching deferred to the deployment/caching phase)
  - `getProducts(params: { category?: string; q?: string; page?: number; size?: number }):
    Promise<PagedResponse<ProductSummary>>` — GET `/api/v1/products` with
    `categorySlug`/`q`/`page`/`size` query params; uncached (pages are force-dynamic; caching deferred to the deployment/caching phase)
  - `getProduct(slug: string): Promise<ProductDetail | null>` — GET
    `/api/v1/products/{slug}`; returns `null` on 404 (page calls `notFound()`);
    uncached (pages are force-dynamic; caching deferred to the deployment/caching phase)
  - Non-OK responses (other than the 404 case above) throw `ApiUnavailableError`;
    route-level `error.tsx` renders a friendly "kitchen's offline" state with a retry.
- **URL params are the state.** `/products?category=<slug>&q=<term>&page=<n>` (page is
  0-based, matching Spring). Filter chips and pagination are plain `<Link>`s that
  rewrite params; the search box is a small client component submitting via router
  navigation. No client state library.
- **Client islands only where interactivity demands:** `search-box.tsx` and
  `image-gallery.tsx` (thumbnail selection). Everything else stays server.
- **Images:** rendered with `next/image`; `next.config.ts` gets `remotePatterns` for
  `images.unsplash.com` (seed data) and the R2 public host placeholder. Missing/broken
  `primaryImageUrl` renders a styled placeholder block (warm background + bread icon),
  never a broken img.
- **Price formatting:** `formatPrice(price: number, currency: string)` in
  `src/lib/format.ts` using `Intl.NumberFormat` (currency from the DTO — `NPR` default;
  Jackson serializes the backend `BigDecimal` as a JSON number).

## TypeScript API types (`src/lib/types.ts`)

Mirrors of the shipped backend DTOs (field names verified against
`com.artisan.crust.dto` on 2026-07-06):

```ts
export interface PagedResponse<T> {
  content: T[]; page: number; size: number;
  totalElements: number; totalPages: number; first: boolean; last: boolean;
}
export interface Category {
  id: number; name: string; slug: string; description: string | null;
  imageUrl: string | null; active: boolean; createdAt: string; updatedAt: string;
}
export interface ProductSummary {
  id: number; slug: string; name: string; price: number; currency: string;
  primaryImageUrl: string | null; categoryName: string; active: boolean;
}
export interface ProductImage {
  id: number; url: string; altText: string | null; sortOrder: number;
  primary: boolean; createdAt: string;
}
export interface ProductDetail {
  id: number; slug: string; name: string; description: string | null;
  price: number; currency: string; stockQuantity: number;
  ingredients: string | null; allergens: string | null; active: boolean;
  category: Category; images: ProductImage[]; createdAt: string; updatedAt: string;
}
```

## File structure

```
frontend/src/
  app/
    layout.tsx               (rewrite: shell with Navbar/Footer, fonts, metadata)
    page.tsx                 (rewrite: home)
    error.tsx                (API-unavailable friendly state)
    products/page.tsx
    products/[slug]/page.tsx
    products/[slug]/not-found.tsx
  components/
    navbar.tsx  footer.tsx  product-card.tsx  category-tile.tsx
    pagination.tsx  search-box.tsx ("use client")  image-gallery.tsx ("use client")
    product-grid.tsx  price.tsx  image-fallback.tsx
    ui/…                     (shadcn primitives added via CLI as needed)
  lib/
    api.ts  types.ts  format.ts  utils.ts (existing)
frontend/.env.local.example   (BACKEND_URL=http://localhost:8080)
backend/scripts/seed-dev.sh
```

## Page behavior

**Home (`/`):** hero section (brand promise + CTA to `/products`); category tiles from
`getCategories()` (each links to `/products?category=<slug>`); "From the oven" featured
strip = first 4 products of `getProducts({ size: 4 })`. Metadata: brand title/description.

**Listing (`/products`):** reads `searchParams` (`category`, `q`, `page`). Chip row =
"All" + active categories (current one highlighted). Grid of `ProductCard`
(image, name, category, price) linking to detail. Empty state ("No treats match — try
another search"). Pagination prev/next + page count from `PagedResponse` (hidden when
`totalPages <= 1`). Title reflects filter (e.g. "Breads — The Artisan Crust").

**Detail (`/products/[slug]`):** `getProduct` → `notFound()` when null. Gallery: main
image + thumbnails from `images` (sorted by `sortOrder`; primary first as initial
selection; fallback block when empty). Right column: name, price, description,
ingredients + allergens (each rendered only when present; allergens visually prominent),
breadcrumb `Home / Products / <Category> / <Name>` (category crumb links to filtered
listing). Out-of-stock (`stockQuantity === 0`): "Sold out today" badge. `generateMetadata`
from product name/description.

## Visual direction (warm artisan)

Design tokens declared once in `globals.css` via Tailwind v4 `@theme`: cream/flour
background, warm brown text, burnt-orange accent, soft-rounded cards, generous
whitespace. Fonts via `next/font/google`: **Fraunces** (display serif, headings) +
**Inter** (body). Photography does the appetite work. Dark mode: keep the
existing CSS-variable mechanism functional but it is not a design focus this phase.
Implementation should use the frontend-design skill (and dataviz is N/A here).

## Seed script (`backend/scripts/seed-dev.sh`)

- Requires the backend running locally and env `ADMIN_EMAIL`/`ADMIN_PASSWORD` (the
  bootstrap admin). Logs in via `POST /api/v1/auth/login` → token.
- Creates 4 categories (Breads, Pastries, Cakes, Cookies) and 12 products (3 per
  category) with names, descriptions, NPR prices, stock, ingredients/allergens, and one
  primary image each via `POST /api/v1/admin/products/{id}/images` — image URLs are
  Unsplash bakery photos.
- **Idempotent:** before creating, checks existence via public endpoints
  (`GET /api/v1/categories/<slug>`, `GET /api/v1/products/<slug>`) and skips items that
  already exist. Safe to rerun.
- Plain bash + `curl` + `jq` (documented requirement). Exits non-zero with a clear
  message if login fails or the backend is down. Never wired into app startup.

## Error handling summary

| Failure | Behavior |
|---|---|
| Backend down / non-OK | `ApiUnavailableError` → route `error.tsx` friendly state |
| Unknown product slug | `notFound()` → styled 404 |
| Missing/broken image | styled placeholder block via `image-fallback.tsx` |
| Empty listing result | styled empty state with reset-filters link |

## Verification (per the agreed level)

- Every task: `npm run lint` + `npx tsc --noEmit` + `npm run build` green.
- Phase end: drive the real app — seeded backend + `npm run dev`, click through
  home → filter → search → paginate → detail → 404, verify visually (screenshots).
- No JS test framework added this phase.

## Constraints

- Strict TypeScript — no `any`. Server components by default; `"use client"` only for
  the two named islands.
- No new runtime dependencies beyond what's installed (shadcn CLI additions are fine).
- Commit messages plain, no AI attribution.
- Backend is not modified this phase except the additive `scripts/seed-dev.sh`.
