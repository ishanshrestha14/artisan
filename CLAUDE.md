# The Artisan Crust — Project Memory (CLAUDE.md)

> Persistent project context for AI assistance. Read this first in every session.

## 1. Project Summary

**The Artisan Crust** is a full-stack e-commerce & operations platform for a modern
bakery. It has two faces:

- **Customer storefront** — browse the catalog, build a cart, schedule a delivery/pickup
  date & time slot, order custom cakes (with reference-image upload), pay, and track orders.
- **Admin/Staff dashboard** — manage products & inventory, process orders (status
  workflow), approve custom-cake requests, manage time-slot capacity, manage users, and
  view sales analytics.

Core domain entities (designed later, not yet built): Users, Products, Categories, Orders,
Order_Items, Custom_Cake_Requests, Time_Slots.

See `PRD.md` for full requirements and `DEPLOYMENT.md` for the production hosting plan.

## 2. Tech Stack (authoritative)

### Backend (`/backend`)
- **Java 21** (LTS) — local JDK at `/opt/homebrew/opt/openjdk@21`. Build/run with
  `JAVA_HOME` pointed there. (Note: a JDK 25 is also on the machine; do **not** build with it.)
- **Spring Boot 3.x**
- **Spring Web**, **Spring Data JPA** (Hibernate), **Spring Security**,
  **Spring Validation** (Jakarta Bean Validation)
- **PostgreSQL Driver**, **Lombok**
- **SpringDoc OpenAPI** (Swagger UI) for API docs
- Build tool: **Maven** (via the bundled `./mvnw` wrapper — no global Maven needed)
- Auth (later): JWT-based, BCrypt password hashing, RBAC (CUSTOMER / ADMIN / STAFF)

### Frontend (`/frontend`)
- **Next.js 14+** (App Router), **TypeScript** (strict), **Tailwind CSS**
- **shadcn/ui** for components

### Data & Infrastructure
- **PostgreSQL 16** (relational source of truth)
- **Redis 7** (caching catalog, session/cart data)
- **Docker & Docker Compose** for local dev (`docker-compose.yml` at repo root)

## 3. Repository Layout (monorepo)

```
/                    # repo root: CLAUDE.md, docker-compose.yml, PRD.md, DEPLOYMENT.md
/backend             # Spring Boot 3 service (Maven)
/frontend            # Next.js 14+ app
```

Backend package root: **`com.artisan.crust`**, with subpackages:
`config`, `controller`, `service`, `repository`, `entity`, `dto`, `exception`.

## 4. Coding Conventions

### Backend
- **Layered architecture**: `Controller → Service → Repository`. Controllers stay thin
  (HTTP + validation + DTO mapping); business logic lives in Services; data access in
  Repositories. Entities never leak out of the service layer — map to/from **DTOs**.
- **Global exception handling** via `@ControllerAdvice` returning standardized error
  responses (place in the `exception` package).
- Use **constructor injection** (Lombok `@RequiredArgsConstructor`), not field injection.
- Use `@Transactional` correctly; avoid N+1 queries (`JOIN FETCH` / `@EntityGraph`).
- Validate request DTOs with Jakarta Bean Validation annotations.
- API base path: **`/api/v1/...`**.
- Document endpoints with SpringDoc/OpenAPI annotations.

### Frontend
- **Functional components** with hooks only (no class components).
- **Strict TypeScript** — no `any`; prefer explicit types/interfaces.
- App Router conventions (server components by default; `"use client"` only where needed).
- Style with Tailwind utility classes; compose UI from **shadcn/ui** primitives.

### General
- Keep the skeleton lean — no business logic, entities, or UI pages until the schema is
  approved (see §6).

## 5. Deployment Target

Bootstrapped / low-cost (~$6.50/mo) — see `DEPLOYMENT.md`.

- **Compute & DB**: single **Hetzner VPS** (CX22/CAX11, 2 vCPU / 4GB / 40GB). Spring Boot,
  Nginx, and **self-hosted PostgreSQL** all run in Docker on this one box. Constrain the
  JVM (e.g. `-Xms512m -Xmx1500m -XX:MaxRAM=2g`) so it shares 4GB with Postgres + OS.
- **Image storage**: **Cloudflare R2** (S3-compatible — the AWS S3 SDK works unchanged;
  10GB free, $0 egress).
- **Frontend hosting**: **Vercel** or **Cloudflare Pages** (free tier) — not on the VPS.
- **CDN / SSL / DDoS**: **Cloudflare** in front of the VPS.
- **Email**: **Resend / Brevo** (not raw Gmail SMTP).
- **Ops**: Hetzner automated backups + nightly `pg_dump` to R2; Uptime Kuma for monitoring.

## 6. Current Status / Next Step

**Phase: skeleton bootstrap.** Goal is only to get backend + frontend + DB running
locally. **No business logic, entities, or UI pages yet.** Next checkpoint (requires user
approval before starting): **database schema design**.
