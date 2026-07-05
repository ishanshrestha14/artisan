# Phase 2B: Auth Backend (+ PRD v1.1 Cleanup) — Design Spec

**Date:** 2026-07-06
**Status:** Approved by user (brainstorming session 2026-07-06)

## Goal

Two deliverables, in order:

1. **PRD v1.1 cleanup** — a docs-only pass over `PRD.md` so it stops contradicting
   CLAUDE.md, DEPLOYMENT.md, and the implemented schema. No new product decisions.
2. **Auth backend** — stateless JWT authentication (register / login / me), BCrypt
   passwords, RBAC, and locking down `/api/v1/admin/**`. This completes the backend half
   of PRD Phase 1 and unblocks cart/orders/admin work.

## Scope

**In scope (auth):**
- `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/auth/me`
- HS256 JWT issuance + validation (Spring Security `oauth2-resource-server`, no
  third-party JWT lib)
- BCrypt password hashing
- Email normalization: `trim().toLowerCase()` at register **and** login (settles the
  citext-drop obligation from Phase 1)
- RBAC: `/api/v1/admin/**` requires `ADMIN` or `STAFF`; public catalog reads stay open
- 401/403 rendered as the standard `ApiError` JSON
- Env-based bootstrap admin (`ADMIN_EMAIL` / `ADMIN_PASSWORD`)

**Out of scope (deliberately deferred):**
- Refresh tokens / token rotation (re-login on expiry for now)
- Forgot-password / email verification (needs an email provider — own slice later)
- OAuth2 / social login
- Frontend auth UI
- Per-user management endpoints (admin user list, block/unblock — PRD §4.2, later phase)

## Part 1 — PRD v1.1 changes (factual alignment only)

- §6.1: "Java 17 or 21" → **Java 21**
- §6.2: single **Next.js (App Router)** app serves storefront *and* admin; drop the
  separate React+Vite admin app
- §6.3: file storage → **Cloudflare R2** (S3-compatible; AWS SDK unchanged)
- §8 Phase 4 deploy targets → defer to `DEPLOYMENT.md` (Hetzner VPS, self-hosted
  Postgres, Vercel/Cloudflare Pages)
- §7: align Users/Categories/Products with the implemented schema (slugs, `currency`,
  normalized `product_images` table instead of `image_urls` array); mark
  Orders/Custom_Cake_Requests/Time_Slots as *indicative — final design in their phase
  spec*
- §3.1: "Email/SMS receipt" → email only (SMS remains a §9 future enhancement)
- §3.3 vs §7 order-status conflict: annotate as *to be resolved in the orders-phase
  spec* — not decided now
- §8 roadmap: re-baseline — mark shipped items done; note image upload/R2 was pulled
  forward from Phase 3
- Header: version 1.1, one-line changelog

Committed as its own docs-only commit before any auth code.

## Part 2 — Auth architecture

### Token model
- **HS256 JWT**, secret from `JWT_SECRET` env. Secret must be ≥ 32 bytes; a dummy
  256-bit default in `application.yml` keeps tests/local dev working.
- **Access token only**, expiry **24h**, configurable via `security.jwt.expiry`
  (Spring `Duration`).
- Claims: `sub` = user id (string), `email`, `role` (enum name, e.g. `ADMIN`).

### Implementation choices
- `spring-boot-starter-oauth2-resource-server` dependency.
- Encoding: `NimbusJwtEncoder` over an `ImmutableSecret`; decoding:
  `NimbusJwtDecoder.withSecretKey(...)` with `MacAlgorithm.HS256`. Beans in `JwtConfig`.
- Authority mapping: `JwtAuthenticationConverter` maps the `role` claim to a single
  `ROLE_<role>` authority.
- Passwords: `BCryptPasswordEncoder` bean.

### Endpoints

| Endpoint | Request | Success | Failures |
|---|---|---|---|
| `POST /api/v1/auth/register` | `RegisterRequest(email, password, fullName)` | **201** `AuthResponse` | 400 validation; **409** email already registered |
| `POST /api/v1/auth/login` | `LoginRequest(email, password)` | **200** `AuthResponse` | **401** generic "Invalid credentials" for unknown email, wrong password, **or disabled account** (no user enumeration) |
| `GET /api/v1/auth/me` | `Authorization: Bearer <jwt>` | **200** `UserResponse` | 401 anonymous/expired; 401 if the token's user no longer exists |

### DTOs (in `dto`)
- `RegisterRequest(@NotBlank @Email String email, @NotBlank @Size(min=8, max=72) String password, @Size(max=120) String fullName)` — `fullName` optional (column is nullable)
- `LoginRequest(@NotBlank String email, @NotBlank String password)`
- `UserResponse(Long id, String email, String fullName, String role, Instant createdAt)` + static `from(User)`
- `AuthResponse(String token, long expiresInSeconds, UserResponse user)`

### Services
- `TokenService` — `String issue(User user)`; owns claims + expiry.
- `AuthService` — `register(RegisterRequest)`, `login(LoginRequest)`,
  `currentUser(Jwt)`. Normalizes email, checks duplicates
  (`existsByEmail` → throw `EmailAlreadyRegisteredException`), verifies BCrypt match +
  `enabled` on login.
- `UserRepository extends JpaRepository<User, Long>` — `Optional<User> findByEmail(String)`,
  `boolean existsByEmail(String)`. (First repository over the Phase 1 `users` table.)

### Security rules (`SecurityConfig` rewrite)
Stateless session, CSRF off, `oauth2ResourceServer(jwt)`:

- **Permit:** `POST /api/v1/auth/register|login`, `GET /api/v1/health`,
  `GET /api/v1/categories/**`, `GET /api/v1/products/**`, Swagger
  (`/swagger-ui/**`, `/v3/api-docs/**`)
- **`/api/v1/admin/**`** → `hasAnyRole("ADMIN", "STAFF")`
- **Anything else** → authenticated
- 401 → `RestAuthenticationEntryPoint`, 403 → `RestAccessDeniedHandler` — both write
  `ApiError` JSON via `ObjectMapper` (placed in `exception` package beside `ApiError`).

`GlobalExceptionHandler` gains: `EmailAlreadyRegisteredException` → **409**.

### Bootstrap admin
`AdminBootstrap` (`ApplicationRunner` in `config`): reads
`admin.bootstrap.email`/`admin.bootstrap.password` (env `ADMIN_EMAIL`/`ADMIN_PASSWORD`,
no defaults). If both set: create the user as `ADMIN` if missing; if it exists with a
lesser role, promote to `ADMIN` (password untouched). No-op when unset — so tests and
plain local runs are unaffected.

### Configuration (`application.yml` additions)
```yaml
security:
  jwt:
    secret: ${JWT_SECRET:dev-only-secret-change-me-0123456789abcdef0123456789abcdef}
    expiry: ${JWT_EXPIRY:24h}
admin:
  bootstrap:
    email: ${ADMIN_EMAIL:}
    password: ${ADMIN_PASSWORD:}
```

### No schema changes
The Phase 1 `users` table already has everything needed (`email` unique,
`password_hash`, `role` check constraint, `enabled`). Hibernate stays `validate`;
no new migrations.

## File structure

```
backend/src/main/java/com/artisan/crust/
  config/      JwtConfig, AdminBootstrap, SecurityConfig (rewrite)
  controller/  AuthController
  dto/         RegisterRequest, LoginRequest, AuthResponse, UserResponse
  exception/   EmailAlreadyRegisteredException,
               RestAuthenticationEntryPoint, RestAccessDeniedHandler,
               GlobalExceptionHandler (add 409 handler)
  repository/  UserRepository
  service/     AuthService, TokenService
```

## Testing (TDD, Testcontainers + MockMvc as in prior phases)

- `AuthApiTest` — register 201 + usable token; login round-trip; `/me`; email
  lowercased on register and matched case-insensitively on login; duplicate email 409;
  weak password 400; bad password 401; unknown email 401 (same body as bad password);
  disabled user 401.
- `SecurityRulesTest` — anon on `/api/v1/admin/**` → 401 `ApiError`; CUSTOMER token →
  403 `ApiError`; ADMIN and STAFF tokens → pass through; public catalog GETs and
  health/Swagger still open; garbage/expired token → 401.
- `AdminBootstrapTest` — creates admin when configured + missing; promotes existing
  CUSTOMER; no-op when unset.
- Existing catalog/upload tests must stay green (admin write tests will need an ADMIN
  token helper — add a small test fixture that registers/promotes and issues tokens).

## Risks / notes

- Locking down `/api/v1/admin/**` **breaks every existing admin API test** — the plan
  must include a shared authenticated-MockMvc helper and update those tests in the same
  task as the SecurityConfig change, or the suite goes red mid-phase.
- Register returning 409 leaks account existence; accepted for MVP (standard trade-off).
- Commit conventions: plain messages, no AI attribution.
