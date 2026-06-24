# Phase 2A: Catalog Backend — Design

**Project:** The Artisan Crust
**Date:** 2026-06-24
**Status:** Approved (design)
**Builds on:** Phase 1 schema (Users, Categories, Products, ProductImages — implemented and merged).

## 1. Goal & Scope

Expose the product catalog over a REST API: public read endpoints for the storefront and
admin write endpoints for catalog management, plus direct-to-R2 image uploads via presigned
URLs. This phase adds the `repository`, `service`, `controller`, `dto`, and `exception`
layers on top of the existing Phase 1 entities. **No auth/JWT yet** (deferred); **no orders,
cart, custom cakes, or time slots** (later phases).

## 2. Architecture Rules (binding, from the user)

1. **Never expose JPA entities to the web** — all request/response bodies are DTOs; entities
   stay inside the service layer.
2. **Image uploads go DIRECT to R2 via presigned URLs** — the backend only generates the
   presigned URL + the final object key/public URL and saves the URL string; it never
   proxies image bytes.
3. **Use Spring `Pageable` for all list endpoints.**
4. **Global exception handling via `@RestControllerAdvice`** producing a standard error body.
5. **Slugs are auto-generated from names, with collision handling** (e.g. `chocolate-cake-1`).

## 3. Decisions (settled during brainstorming)

| Decision | Choice |
|---|---|
| Security posture | Endpoints open for now. URL namespaces split: public read `/api/v1/...`, admin write `/api/v1/admin/...`, so securing `/api/v1/admin/**` later is a one-line matcher. |
| Delete semantics | **Soft delete** via `is_active=false`. Public endpoints return active rows only; admin sees/restores inactive. Nothing is physically removed. |
| Upload flow | **Generic presign + URL in payloads.** One `POST /api/v1/admin/uploads/presign` returns `{objectKey, uploadUrl, publicUrl}`; the client PUTs bytes to R2, then passes the returned `publicUrl` string in normal payloads. |
| R2 testing | **Real `S3Presigner` with dummy creds.** Presigning is a local crypto operation (no network); tests assert the presigned URL's structure. |
| Product responses | **Two shapes:** `ProductSummaryResponse` (lists) and `ProductDetailResponse` (get-by-slug). |
| Slugs | Generated on create; **immutable on rename**. No manual slug field in 2A. |
| Paging payload | Custom `PagedResponse<T>` wrapper (avoids Spring `PageImpl` JSON instability). |

## 4. Endpoint Surface

All lists accept Spring `Pageable` (`page`, `size`, `sort`).

### Public (read-only; active rows only)
| Method | Path | Notes |
|---|---|---|
| GET | `/api/v1/categories` | paged list of active categories |
| GET | `/api/v1/categories/{slug}` | active category by slug → 404 if missing/inactive |
| GET | `/api/v1/products` | paged; optional filters `categorySlug`, `q` (name contains, case-insensitive); active only |
| GET | `/api/v1/products/{slug}` | active product detail (incl. ordered images, category) → 404 if missing/inactive |

### Admin (open for now, under `/admin`)
| Method | Path | Notes |
|---|---|---|
| POST | `/api/v1/admin/categories` | create → 201 |
| PUT | `/api/v1/admin/categories/{id}` | update |
| DELETE | `/api/v1/admin/categories/{id}` | soft delete (set inactive) → 204 |
| GET | `/api/v1/admin/categories` | paged, includes inactive |
| POST | `/api/v1/admin/products` | create → 201 |
| PUT | `/api/v1/admin/products/{id}` | update |
| DELETE | `/api/v1/admin/products/{id}` | soft delete → 204 |
| GET | `/api/v1/admin/products` | paged, includes inactive; optional `categoryId`, `q` |
| POST | `/api/v1/admin/products/{id}/images` | attach image from an uploaded `url` → 201 |
| PUT | `/api/v1/admin/products/{id}/images/{imageId}` | update altText/sortOrder/isPrimary |
| DELETE | `/api/v1/admin/products/{id}/images/{imageId}` | remove image → 204 |
| POST | `/api/v1/admin/uploads/presign` | returns presigned PUT url + public url |

## 5. DTOs (in `com.artisan.crust.dto`)

- **Category:** `CategoryRequest { @NotBlank name; String description; String imageUrl; Boolean active }`
  → `CategoryResponse { id, name, slug, description, imageUrl, active, createdAt, updatedAt }`
- **Product:** `ProductRequest { @NotBlank name; String description; @NotNull @DecimalMin("0.0") BigDecimal price; @Size(min=3,max=3) String currency (default "NPR"); @NotNull Long categoryId; @Min(0) int stockQuantity; String ingredients; String allergens; Boolean active }`
  - `ProductSummaryResponse { id, slug, name, price, currency, primaryImageUrl, categoryName, active }`
  - `ProductDetailResponse { id, slug, name, description, price, currency, stockQuantity, ingredients, allergens, active, category: CategoryResponse, images: List<ProductImageResponse>, createdAt, updatedAt }`
- **Image:** `ProductImageRequest { @NotBlank url; @Size(max=200) String altText; int sortOrder; boolean isPrimary }`
  → `ProductImageResponse { id, url, altText, sortOrder, primary, createdAt }`
- **Presign:** `PresignRequest { @NotBlank contentType; String originalFileName }`
  → `PresignResponse { objectKey, uploadUrl, publicUrl, expiresInSeconds }`
- **Paging:** `PagedResponse<T> { List<T> content; int page; int size; long totalElements; int totalPages; boolean first; boolean last }` (built from a `Page<T>`).

Mapping entity↔DTO is done in the service layer (plain mapper methods/components; no entity
leaks to controllers).

## 6. Slug Generation (rule #5)

`SlugService`:
- `slugify(String name)` → lowercase, transliterate to ASCII, replace runs of non-alphanumeric
  with `-`, trim leading/trailing `-`. Empty result falls back to `"item"`.
- `generateUnique(String base, Predicate<String> exists)` → returns `base`, else `base-1`,
  `base-2`, … until `exists` is false.
- Category and product services call it on create with `repo::existsBySlug`. Slugs are
  **global-unique per table** (matches the Phase 1 UNIQUE constraints) and immutable afterward.

## 7. Image Management

- `POST /products/{id}/images` creates a `ProductImage` from the supplied `url` (already in R2).
- Setting `isPrimary=true` (on create or update) first clears any existing primary for that
  product, then sets the new one — respecting the DB partial-unique index
  (`≤1 primary per product`).
- `sortOrder` controls display order; `ProductDetailResponse.images` is returned ordered by
  `(sortOrder, id)`.
- Deleting a product image is a hard delete of that row (images are not soft-deleted).

## 8. R2 Storage / Presign (rule #2)

- `R2Properties` (`@ConfigurationProperties(prefix="r2")`): `endpoint`, `region` (default
  `auto`), `accessKey`, `secretKey`, `bucket`, `publicBaseUrl`. Supplied via env in real
  environments; dummy values in tests/local.
- A `@Configuration` provides an `S3Presigner` bean built from those properties (R2 is
  S3-compatible; path-style access, region `auto`).
- `StorageService.presignUpload(PresignRequest)`:
  - Validates `contentType` ∈ {`image/jpeg`, `image/png`, `image/webp`} → else 400.
  - Builds a collision-free `objectKey`, e.g. `products/{UUID}.{ext}` (ext derived from
    contentType).
  - Presigns a **PUT** object request, expiry **5 minutes**, returning `uploadUrl`.
  - Computes `publicUrl = publicBaseUrl + "/" + objectKey`.
- The backend stores only URL strings (in `categories.image_url` or `product_images.url`); it
  never uploads/serves bytes.

## 9. Error Handling (rule #4)

`GlobalExceptionHandler` (`@RestControllerAdvice`) → `ApiError`:

```
ApiError { Instant timestamp; int status; String error; String message; String path;
           List<FieldError> fieldErrors; }   // FieldError { field, message }
```

| Exception | HTTP |
|---|---|
| `ResourceNotFoundException` (custom) | 404 |
| `MethodArgumentNotValidException` / `ConstraintViolationException` | 400 (+ fieldErrors) |
| `HttpMessageNotReadableException` (malformed JSON) | 400 |
| `IllegalArgumentException` (e.g. bad contentType, unknown categoryId surfaced as 400/409) | 400 |
| `DataIntegrityViolationException` (unexpected duplicate/constraint) | 409 |
| fallback `Exception` | 500 (generic message; details logged, not leaked) |

## 10. Components & Files (by package)

- `config`: `R2Properties`, `StorageConfig` (S3Presigner bean), update `SecurityConfig`
  (permit `/api/v1/**` incl. `/api/v1/admin/**` for now; keep Swagger open).
- `exception`: `ApiError`, `FieldError`, `ResourceNotFoundException`, `GlobalExceptionHandler`.
- `repository`: `CategoryRepository`, `ProductRepository` (filtered list via JPA
  Specifications or `@Query`), `ProductImageRepository`.
- `service`: `SlugService`, `StorageService`, `CategoryService`, `ProductService`,
  `ProductImageService` (+ small mapper components or static mappers).
- `dto`: as in §5.
- `controller`: `CategoryController`, `ProductController` (public); `AdminCategoryController`,
  `AdminProductController`, `AdminProductImageController`, `UploadController` (admin).

## 11. Testing Strategy

- **Controller integration tests** — `@SpringBootTest` + MockMvc on a Testcontainers Postgres
  (reusing the Phase 1 `AbstractIntegrationTest`): create/read/update/soft-delete flows,
  public-vs-admin active visibility, pagination, filtering/search, validation → `ApiError`
  shape, 404/409 paths, and image primary-switching.
- **Repository tests** — filtered product queries (by category, by search term, active flag).
- **`SlugService` unit test** — slugify rules + collision suffixing (`-1`, `-2`).
- **`StorageService` test** — real `S3Presigner` + dummy creds/endpoint; assert the presigned
  URL host/bucket/key and `X-Amz-Signature`/`X-Amz-Expires` query params; assert bad
  contentType is rejected.
- Hibernate `ddl-auto=validate` remains; no schema changes are expected in 2A (all needed
  tables exist). If any column proves missing, that is a flag to revisit — not an ad-hoc
  migration without surfacing it.

## 12. Out of Scope

Auth/JWT/RBAC, real R2 credentials/buckets, orders/cart/custom-cakes/time-slots, the actual
client UI, rate limiting, and image post-processing (thumbnails). The R2 object cleanup on
image/product deletion (deleting the actual R2 object) is **deferred** — 2A only removes the
DB row/URL; document this as a known follow-up.

## 13. Known Follow-ups (tracked, not built here)

- Secure `/api/v1/admin/**` once JWT/RBAC lands.
- Implement app-level email lowercase normalization in the auth phase (separate obligation
  from Phase 1; unrelated to catalog but tracked project-wide).
- Delete the actual R2 object when an image/product is removed.
