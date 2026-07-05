# Phase 2B: Auth Backend (+ PRD v1.1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship stateless JWT auth (register/login/me), BCrypt passwords, RBAC lockdown of `/api/v1/admin/**`, and an env-based bootstrap admin — preceded by a docs-only PRD v1.1 alignment pass.

**Architecture:** Spring Security `oauth2-resource-server` with HS256 symmetric JWTs (no third-party JWT lib). `TokenService` issues tokens; `AuthService` owns register/login/me business logic; `SecurityConfig` is rewritten from permit-all to real rules with 401/403 rendered as `ApiError` JSON. No schema changes — the Phase 1 `users` table already fits.

**Tech Stack:** Java 21, Spring Boot 3.5.x, Spring Security (oauth2-resource-server + Nimbus), Spring Data JPA, PostgreSQL 16, Testcontainers, MockMvc, spring-security-test (already in pom), JUnit 5, AssertJ.

**Spec:** `docs/superpowers/specs/2026-07-06-phase2b-auth-backend-design.md`

## Global Constraints

- Java 21 only. All Maven commands run **from `backend/`** prefixed with `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home`, using `./mvnw`.
- Package root `com.artisan.crust`; new code in `config`, `controller`, `dto`, `exception`, `repository`, `service`.
- **No schema changes.** Hibernate stays `ddl-auto=validate`; the Phase 1 `users` table (unique email, `password_hash`, role check constraint, `enabled`) is used as-is. If a column seems missing, stop and surface it.
- Entities never cross the HTTP boundary — DTOs only, mapped via static `from(...)` factories.
- **Email normalization:** `trim().toLowerCase()` on every email before storage or lookup (register, login, bootstrap).
- All auth failures on login return **401 with the generic message "Invalid credentials"** — never reveal whether the email exists or the account is disabled.
- JWT secret must be ≥ 32 bytes (HS256). Dev default lives in `application.yml`; prod overrides via `JWT_SECRET`.
- Error responses use the existing `ApiError` shape, including 401/403 from the security layer.
- Commit messages: plain, **no AI/Claude attribution of any kind**. Git author already configured.
- Branch: `feat/phase2b-auth-backend`.

---

## File Structure

```
backend/src/main/java/com/artisan/crust/
  config/      JwtProperties, JwtConfig, AdminBootstrapProperties, AdminBootstrap,
               SecurityConfig (rewritten)
  controller/  AuthController
  dto/         RegisterRequest, LoginRequest, UserResponse, AuthResponse
  exception/   EmailAlreadyRegisteredException, InvalidCredentialsException,
               RestAuthenticationEntryPoint, RestAccessDeniedHandler,
               GlobalExceptionHandler (2 handlers added)
  repository/  UserRepository
  service/     TokenService, AuthService
```

---

## Task 1: PRD v1.1 cleanup (docs only)

**Files:**
- Modify: `PRD.md` (repo root)

**Interfaces:** none (documentation). Every change below is factual alignment with CLAUDE.md / DEPLOYMENT.md / implemented code — no new product decisions.

- [ ] **Step 1: Bump version header and add changelog**

In the header block at the top of `PRD.md`, replace:

```markdown
**Document Version:** 1.0  
**Date:** June 24, 2026  
**Author:** Ishan Shrestha
```

with:

```markdown
**Document Version:** 1.1  
**Date:** July 6, 2026 (v1.0: June 24, 2026)  
**Author:** Ishan Shrestha

> **v1.1 changelog:** Aligned tech stack, storage, deployment, and schema sections with
> decisions recorded in `CLAUDE.md` / `DEPLOYMENT.md` and the implemented Phase 1–2A
> code. Re-baselined the roadmap. No new product decisions.
```

- [ ] **Step 2: Fix the SMS contradiction (§3.1)**

Replace:

```markdown
5. Payment processed -> Order confirmed -> Email/SMS receipt sent.
```

with:

```markdown
5. Payment processed -> Order confirmed -> Email receipt sent. (SMS: see §9 Future Enhancements.)
```

- [ ] **Step 3: Annotate the order-status conflict (§3.3)**

Immediately after the last numbered step of §3.3 ("Driver completes delivery -> Status changes to 'Delivered'."), add:

```markdown
> Status names above are indicative. The authoritative order-status enum — and its
> interplay with payment status and custom-cake approval — will be finalized in the
> orders-phase design spec.
```

- [ ] **Step 4: Update tech stack (§6.1, §6.2, §6.3)**

In §6.1 replace `- **Language:** Java 17 or 21` with `- **Language:** Java 21 (LTS)`.

In §6.2 replace:

```markdown
- **Client Storefront:** Next.js (React) - _Chosen for SEO and fast initial loads._
- **Admin Dashboard:** React.js (Vite) + Tailwind CSS + Shadcn UI.
```

with:

```markdown
- **Single Next.js 14+ (App Router) app** serving both the customer storefront and the
  admin dashboard - _SEO + fast initial loads for the storefront, one codebase to maintain._
- **Language & styling:** TypeScript (strict), Tailwind CSS, shadcn/ui components.
```

In §6.3 replace:

```markdown
- **File Storage:** AWS S3 or Cloudinary (For storing product images and custom cake reference photos).
```

with:

```markdown
- **File Storage:** Cloudflare R2 (S3-compatible; the AWS S3 SDK works unchanged) for
  product images and custom cake reference photos. _Implemented in Phase 2A via
  presigned direct-to-R2 uploads._
```

- [ ] **Step 5: Align §7 schema with implemented tables**

Replace the `Users`, `Products`, and `Categories` bullet lines with:

```markdown
- **Users:** `id`, `email` (unique, stored lowercase), `password_hash`, `full_name`, `role` (CUSTOMER, ADMIN, STAFF), `enabled`, `created_at`, `updated_at`. _(Implemented — Flyway V1.)_
- **Products:** `id`, `name`, `slug`, `description`, `price`, `currency` (default `NPR`), `category_id`, `stock_quantity`, `ingredients`, `allergens`, `is_active`, `created_at`, `updated_at`. _(Implemented — Flyway V2.)_
- **Categories:** `id`, `name`, `slug`, `description`, `image_url`, `is_active`, `created_at`, `updated_at`. _(Implemented — Flyway V2.)_
- **Product_Images:** `id`, `product_id`, `url`, `alt_text`, `sort_order`, `is_primary`, `created_at`. _(Implemented — Flyway V2; replaces the earlier `image_urls` array idea.)_
```

Immediately after the remaining bullets (`Orders`, `Order_Items`, `Custom_Cake_Requests`, `Time_Slots`), add:

```markdown
> Orders, Order_Items, Custom_Cake_Requests, and Time_Slots above are indicative only —
> their final design lands in the corresponding phase specs.
```

- [ ] **Step 6: Re-baseline the roadmap (§8)**

Annotate Phase 1 bullets:

```markdown
- ✅ Setup Spring Boot project, PostgreSQL, and Docker. _(Shipped 2026-06-24.)_
- ⏳ Implement User Authentication (JWT) and Role-Based Access Control. _(In progress — Phase 2B spec approved 2026-07-06.)_
- ✅ Build Product and Category CRUD APIs. _(Shipped 2026-06-24 as "Phase 2A", including product-image management and R2 presigned uploads pulled forward from Phase 3.)_
- ⏳ Develop the Client-side Home page and Product Catalog (with search/filter).
```

In Phase 3, annotate the image bullet:

```markdown
- ✅ Implement image-upload storage integration. _(Done early: Cloudflare R2 presigned uploads, Phase 2A.)_
```

In Phase 4, replace the testing bullet with:

```markdown
- Testing is continuous (TDD with JUnit + Testcontainers since Phase 1), not deferred to this phase.
```

and replace the deployment bullet with:

```markdown
- Deploy per `DEPLOYMENT.md`: Hetzner VPS (Docker: Spring Boot + Nginx + self-hosted PostgreSQL), frontend on Vercel/Cloudflare Pages, Cloudflare CDN/SSL in front.
```

- [ ] **Step 7: Review the diff and commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git diff PRD.md   # sanity-check: docs-only, no code touched
git add PRD.md
git commit -m "docs: align PRD v1.1 with implemented stack and re-baseline roadmap"
```

---

## Task 2: JWT infrastructure (properties, encoder/decoder, TokenService)

**Files:**
- Modify: `backend/pom.xml` (add oauth2-resource-server starter)
- Modify: `backend/src/main/resources/application.yml` (add `security.jwt.*`)
- Create: `backend/src/main/java/com/artisan/crust/config/JwtProperties.java`
- Create: `backend/src/main/java/com/artisan/crust/config/JwtConfig.java`
- Create: `backend/src/main/java/com/artisan/crust/service/TokenService.java`
- Test: `backend/src/test/java/com/artisan/crust/service/TokenServiceTest.java`

**Interfaces:**
- Consumes: `User` entity (Phase 1): `getId(): Long`, `getEmail(): String`, `getRole(): Role`.
- Produces:
  - `JwtProperties(String secret, Duration expiry)` — `@ConfigurationProperties("security.jwt")`.
  - Beans `JwtEncoder` and `JwtDecoder` (HS256, symmetric secret).
  - `TokenService`: `String issue(User user)` (claims: `sub`=id, `email`, `role`), `long expirySeconds()`.

- [ ] **Step 1: Add the resource-server starter to `backend/pom.xml`**

Inside `<dependencies>`, directly after the existing `spring-boot-starter-security` dependency, add:

```xml
		<dependency>
			<groupId>org.springframework.boot</groupId>
			<artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
		</dependency>
```

- [ ] **Step 2: Add JWT config to `application.yml`**

Append at the root level (after the `r2:` block):

```yaml
security:
  jwt:
    # HS256 secret, must be >= 32 bytes. Override in prod via JWT_SECRET.
    secret: ${JWT_SECRET:dev-only-secret-change-me-0123456789abcdef0123456789abcdef}
    expiry: ${JWT_EXPIRY:24h}
```

- [ ] **Step 3: Write the failing test**

`backend/src/test/java/com/artisan/crust/service/TokenServiceTest.java` (pure unit, no Spring context):

```java
package com.artisan.crust.service;

import com.artisan.crust.config.JwtProperties;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TokenServiceTest {

    private static final String SECRET =
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private final JwtProperties props = new JwtProperties(SECRET, Duration.ofHours(24));

    private final SecretKeySpec key =
            new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");

    private final TokenService service =
            new TokenService(new NimbusJwtEncoder(new ImmutableSecret<>(key)), props);

    private final JwtDecoder decoder =
            NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();

    @Test
    void issueEncodesSubjectEmailRoleAndExpiry() {
        User user = new User();
        user.setEmail("admin@artisan.test");
        user.setRole(Role.ADMIN);
        ReflectionTestUtils.setField(user, "id", 42L);

        String token = service.issue(user);
        Jwt jwt = decoder.decode(token);

        assertThat(jwt.getSubject()).isEqualTo("42");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("admin@artisan.test");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getExpiresAt()).isAfter(Instant.now().plus(Duration.ofHours(23)));
    }

    @Test
    void expirySecondsExposesConfiguredDuration() {
        assertThat(service.expirySeconds()).isEqualTo(86400L);
    }
}
```

- [ ] **Step 4: Run the test to verify it fails**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=TokenServiceTest
```
Expected: FAIL — compile error (`JwtProperties`, `TokenService` don't exist).

- [ ] **Step 5: Create `JwtProperties`**

```java
package com.artisan.crust.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "security.jwt")
public record JwtProperties(String secret, Duration expiry) {
}
```

- [ ] **Step 6: Create `JwtConfig`**

```java
package com.artisan.crust.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    private static SecretKey key(JwtProperties props) {
        return new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public JwtEncoder jwtEncoder(JwtProperties props) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key(props)));
    }

    @Bean
    public JwtDecoder jwtDecoder(JwtProperties props) {
        return NimbusJwtDecoder.withSecretKey(key(props)).macAlgorithm(MacAlgorithm.HS256).build();
    }
}
```

- [ ] **Step 7: Create `TokenService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.config.JwtProperties;
import com.artisan.crust.entity.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final JwtProperties props;

    public TokenService(JwtEncoder encoder, JwtProperties props) {
        this.encoder = encoder;
        this.props = props;
    }

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(user.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(props.expiry()))
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long expirySeconds() {
        return props.expiry().toSeconds();
    }
}
```

- [ ] **Step 8: Run the test to verify it passes**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=TokenServiceTest
```
Expected: PASS (2 tests).

- [ ] **Step 9: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/pom.xml backend/src/main/resources/application.yml backend/src/main/java/com/artisan/crust/config/Jwt* backend/src/main/java/com/artisan/crust/service/TokenService.java backend/src/test/java/com/artisan/crust/service/TokenServiceTest.java
git commit -m "feat(auth): add JWT token infrastructure (config, TokenService)"
```

---

## Task 3: Registration and login

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/repository/UserRepository.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/RegisterRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/LoginRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/UserResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/AuthResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/exception/EmailAlreadyRegisteredException.java`
- Create: `backend/src/main/java/com/artisan/crust/exception/InvalidCredentialsException.java`
- Modify: `backend/src/main/java/com/artisan/crust/exception/GlobalExceptionHandler.java` (add 409 + 401 handlers)
- Modify: `backend/src/main/java/com/artisan/crust/config/SecurityConfig.java` (add `PasswordEncoder` bean only — chain rewrite is Task 4)
- Create: `backend/src/main/java/com/artisan/crust/service/AuthService.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/AuthController.java`
- Test: `backend/src/test/java/com/artisan/crust/controller/AuthApiTest.java`

**Interfaces:**
- Consumes: `TokenService.issue(User)`, `TokenService.expirySeconds()` (Task 2); `User`/`Role` entities; `ApiError`/`GlobalExceptionHandler` (Phase 2A).
- Produces:
  - `UserRepository extends JpaRepository<User, Long>`: `Optional<User> findByEmail(String)`, `boolean existsByEmail(String)`.
  - `RegisterRequest(String email, String password, String fullName)`, `LoginRequest(String email, String password)`.
  - `UserResponse(Long id, String email, String fullName, String role, Instant createdAt)` + static `from(User)`.
  - `AuthResponse(String token, long expiresInSeconds, UserResponse user)`.
  - `AuthService`: `AuthResponse register(RegisterRequest)`, `AuthResponse login(LoginRequest)`.
  - `PasswordEncoder` bean (BCrypt).
  - Endpoints: `POST /api/v1/auth/register` (201/400/409), `POST /api/v1/auth/login` (200/401).

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/artisan/crust/controller/AuthApiTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.repository.UserRepository;
import com.artisan.crust.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class AuthApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    private String register(String email, String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password
                                + "\",\"fullName\":\"Test User\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void registerReturnsTokenAndLowercasedUser() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"Jane@Example.COM\",\"password\":\"password123\",\"fullName\":\"Jane\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresInSeconds").value(86400))
                .andExpect(jsonPath("$.user.email").value("jane@example.com"))
                .andExpect(jsonPath("$.user.fullName").value("Jane"))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"));

        assertThat(users.findByEmail("jane@example.com")).isPresent();
    }

    @Test
    void passwordIsStoredHashedNotPlaintext() throws Exception {
        register("hash@x.com", "password123");
        User saved = users.findByEmail("hash@x.com").orElseThrow();
        assertThat(saved.getPasswordHash()).isNotEqualTo("password123").startsWith("$2");
    }

    @Test
    void duplicateEmailDifferentCaseReturns409() throws Exception {
        register("dup@x.com", "password123");
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"DUP@X.com\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void shortPasswordReturns400WithFieldError() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"weak@x.com\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("password"));
    }

    @Test
    void invalidEmailReturns400() throws Exception {
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"password123\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void loginMatchesEmailCaseInsensitively() throws Exception {
        register("kate@x.com", "password123");
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"KATE@X.COM\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("kate@x.com"));
    }

    @Test
    void wrongPasswordReturns401Generic() throws Exception {
        register("wrongpw@x.com", "password123");
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"wrongpw@x.com\",\"password\":\"password999\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void unknownEmailReturns401SameMessage() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"ghost@x.com\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }

    @Test
    void disabledUserCannotLogin() throws Exception {
        register("locked@x.com", "password123");
        User u = users.findByEmail("locked@x.com").orElseThrow();
        u.setEnabled(false);
        users.save(u);

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"locked@x.com\",\"password\":\"password123\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid credentials"));
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AuthApiTest
```
Expected: FAIL — compile error (`UserRepository`, DTOs, service, controller don't exist).

- [ ] **Step 3: Create `UserRepository`**

```java
package com.artisan.crust.repository;

import com.artisan.crust.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
```

- [ ] **Step 4: Create the DTOs**

`RegisterRequest.java`:

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email String email,
        @NotBlank @Size(min = 8, max = 72) String password,
        @Size(max = 120) String fullName) {
}
```

`LoginRequest.java`:

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank String email,
        @NotBlank String password) {
}
```

`UserResponse.java`:

```java
package com.artisan.crust.dto;

import com.artisan.crust.entity.User;

import java.time.Instant;

public record UserResponse(
        Long id,
        String email,
        String fullName,
        String role,
        Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(),
                user.getRole().name(), user.getCreatedAt());
    }
}
```

`AuthResponse.java`:

```java
package com.artisan.crust.dto;

public record AuthResponse(String token, long expiresInSeconds, UserResponse user) {
}
```

- [ ] **Step 5: Create the auth exceptions and wire them into the handler**

`EmailAlreadyRegisteredException.java`:

```java
package com.artisan.crust.exception;

public class EmailAlreadyRegisteredException extends RuntimeException {

    public EmailAlreadyRegisteredException(String email) {
        super("Email already registered: " + email);
    }
}
```

`InvalidCredentialsException.java`:

```java
package com.artisan.crust.exception;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid credentials");
    }
}
```

In `GlobalExceptionHandler.java`, add these two methods (directly after `handleNotFound`):

```java
    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    public ResponseEntity<ApiError> handleEmailConflict(EmailAlreadyRegisteredException ex, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, ex.getMessage(), req, List.of());
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiError> handleInvalidCredentials(InvalidCredentialsException ex, HttpServletRequest req) {
        return build(HttpStatus.UNAUTHORIZED, ex.getMessage(), req, List.of());
    }
```

- [ ] **Step 6: Add the `PasswordEncoder` bean to `SecurityConfig`**

Add inside the existing `SecurityConfig` class (keep the current filter chain untouched — Task 4 rewrites it):

```java
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
```

with imports:

```java
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
```

- [ ] **Step 7: Create `AuthService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.dto.AuthResponse;
import com.artisan.crust.dto.LoginRequest;
import com.artisan.crust.dto.RegisterRequest;
import com.artisan.crust.dto.UserResponse;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.exception.EmailAlreadyRegisteredException;
import com.artisan.crust.exception.InvalidCredentialsException;
import com.artisan.crust.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public AuthService(UserRepository users, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = normalize(req.email());
        if (users.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException(email);
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName());
        user.setRole(Role.CUSTOMER);
        return toAuthResponse(users.save(user));
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req) {
        User user = users.findByEmail(normalize(req.email()))
                .filter(u -> passwordEncoder.matches(req.password(), u.getPasswordHash()))
                .filter(User::isEnabled)
                .orElseThrow(InvalidCredentialsException::new);
        return toAuthResponse(user);
    }

    /** Emails are stored and matched lowercase (citext was dropped in Phase 1). */
    public static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private AuthResponse toAuthResponse(User user) {
        return new AuthResponse(tokenService.issue(user), tokenService.expirySeconds(),
                UserResponse.from(user));
    }
}
```

- [ ] **Step 8: Create `AuthController`**

```java
package com.artisan.crust.controller;

import com.artisan.crust.dto.AuthResponse;
import com.artisan.crust.dto.LoginRequest;
import com.artisan.crust.dto.RegisterRequest;
import com.artisan.crust.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest req) {
        return authService.register(req);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }
}
```

- [ ] **Step 9: Run the test to verify it passes**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AuthApiTest
```
Expected: PASS (9 tests). (The security chain still permits everything — lockdown is Task 4.)

- [ ] **Step 10: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/repository/UserRepository.java backend/src/main/java/com/artisan/crust/dto backend/src/main/java/com/artisan/crust/exception backend/src/main/java/com/artisan/crust/service/AuthService.java backend/src/main/java/com/artisan/crust/controller/AuthController.java backend/src/main/java/com/artisan/crust/config/SecurityConfig.java backend/src/test/java/com/artisan/crust/controller/AuthApiTest.java
git commit -m "feat(auth): add registration and login endpoints"
```

---

## Task 4: Security lockdown (RBAC rules + ApiError 401/403 + fix existing tests)

This task flips `/api/v1/admin/**` from open to ADMIN/STAFF-only, which **breaks 22 existing test call sites**. All fixes land in this same task so the suite is green at the end.

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/exception/RestAuthenticationEntryPoint.java`
- Create: `backend/src/main/java/com/artisan/crust/exception/RestAccessDeniedHandler.java`
- Modify: `backend/src/main/java/com/artisan/crust/config/SecurityConfig.java` (full rewrite)
- Modify: `backend/src/test/java/com/artisan/crust/AbstractIntegrationTest.java` (add `adminJwt()` helper)
- Modify: `backend/src/test/java/com/artisan/crust/controller/CategoryApiTest.java` (6 call sites)
- Modify: `backend/src/test/java/com/artisan/crust/controller/ProductApiTest.java` (6 call sites)
- Modify: `backend/src/test/java/com/artisan/crust/controller/ProductImageApiTest.java` (4 call sites)
- Modify: `backend/src/test/java/com/artisan/crust/controller/UploadControllerTest.java` (2 call sites)
- Modify: `backend/src/test/java/com/artisan/crust/exception/GlobalExceptionHandlerTest.java` (4 call sites on `/test-errors/**`)
- Test: `backend/src/test/java/com/artisan/crust/controller/SecurityRulesTest.java`

**Interfaces:**
- Consumes: `JwtDecoder` bean (Task 2); `POST /api/v1/auth/register|login` and `UserRepository` (Task 3); `ApiError` (Phase 2A); `spring-security-test` (already in pom).
- Produces:
  - Security rules: auth endpoints + public GETs open; `/api/v1/admin/**` → `ROLE_ADMIN`/`ROLE_STAFF`; everything else authenticated; 401/403 as `ApiError` JSON.
  - `AbstractIntegrationTest.adminJwt(): RequestPostProcessor` — used by any test hitting admin endpoints from now on.

- [ ] **Step 1: Write the failing test**

`backend/src/test/java/com/artisan/crust/controller/SecurityRulesTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.UserRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class SecurityRulesTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    private String registerAndGetToken(String email) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    /** Registers, promotes via repository, then logs in again so the token carries the new role. */
    private String tokenWithRole(String email, Role role) throws Exception {
        registerAndGetToken(email);
        User user = users.findByEmail(email).orElseThrow();
        user.setRole(role);
        users.save(user);
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    @Test
    void anonymousAdminRequestReturns401ApiError() throws Exception {
        mvc.perform(get("/api/v1/admin/categories"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/v1/admin/categories"));
    }

    @Test
    void customerTokenOnAdminReturns403ApiError() throws Exception {
        String token = registerAndGetToken("customer@x.com");
        mvc.perform(get("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void adminTokenOnAdminReturns200() throws Exception {
        String token = tokenWithRole("boss@x.com", Role.ADMIN);
        mvc.perform(get("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void staffTokenOnAdminReturns200() throws Exception {
        String token = tokenWithRole("baker@x.com", Role.STAFF);
        mvc.perform(get("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void garbageTokenReturns401() throws Exception {
        mvc.perform(get("/api/v1/admin/categories")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void publicEndpointsRemainOpen() throws Exception {
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/categories")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/products")).andExpect(status().isOk());
    }

    @Test
    void unknownAuthenticatedPathRequiresAuth() throws Exception {
        mvc.perform(get("/api/v1/nonexistent"))
                .andExpect(status().isUnauthorized());
    }
}
```

- [ ] **Step 2: Run the test to verify it fails**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=SecurityRulesTest
```
Expected: FAIL — anonymous admin request currently returns 200, not 401.

- [ ] **Step 3: Create `RestAuthenticationEntryPoint`**

```java
package com.artisan.crust.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/** Renders 401s from the security filter chain as our standard ApiError JSON. */
@Component
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ObjectMapper objectMapper;

    public RestAuthenticationEntryPoint(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        writeApiError(objectMapper, request, response, HttpStatus.UNAUTHORIZED, "Authentication required");
    }

    static void writeApiError(ObjectMapper mapper, HttpServletRequest request,
                              HttpServletResponse response, HttpStatus status,
                              String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        ApiError body = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(),
                message, request.getRequestURI(), List.of());
        mapper.writeValue(response.getOutputStream(), body);
    }
}
```

- [ ] **Step 4: Create `RestAccessDeniedHandler`**

```java
package com.artisan.crust.exception;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Renders 403s from the security filter chain as our standard ApiError JSON. */
@Component
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    public RestAccessDeniedHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        RestAuthenticationEntryPoint.writeApiError(objectMapper, request, response,
                HttpStatus.FORBIDDEN, "Access denied");
    }
}
```

- [ ] **Step 5: Rewrite `SecurityConfig`**

Replace the entire file with (keeps the `PasswordEncoder` bean from Task 3):

```java
package com.artisan.crust.config;

import com.artisan.crust.exception.RestAccessDeniedHandler;
import com.artisan.crust.exception.RestAuthenticationEntryPoint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Stateless JWT security. Public reads and auth endpoints are open; the admin
 * namespace requires ADMIN or STAFF; everything else requires authentication.
 * 401/403 are rendered as ApiError JSON.
 */
@Configuration
public class SecurityConfig {

    private final RestAuthenticationEntryPoint entryPoint;
    private final RestAccessDeniedHandler deniedHandler;

    public SecurityConfig(RestAuthenticationEntryPoint entryPoint, RestAccessDeniedHandler deniedHandler) {
        this.entryPoint = entryPoint;
        this.deniedHandler = deniedHandler;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/health",
                                "/api/v1/categories/**",
                                "/api/v1/products/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html")
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN", "STAFF")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(entryPoint))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler));
        return http.build();
    }

    /** Maps the single "role" claim (e.g. ADMIN) to a ROLE_-prefixed authority. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
```

- [ ] **Step 6: Add the `adminJwt()` helper to `AbstractIntegrationTest`**

Add to `backend/src/test/java/com/artisan/crust/AbstractIntegrationTest.java` (new imports + one method; the container setup is untouched):

```java
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
```

```java
    /**
     * Fabricates an authenticated ADMIN principal for MockMvc requests, bypassing
     * token issuance. Use for tests whose subject is an admin endpoint's behavior,
     * not the auth flow itself (SecurityRulesTest/AuthApiTest use real tokens).
     */
    protected static RequestPostProcessor adminJwt() {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject("1")
                        .claim("email", "admin@test.local")
                        .claim("role", "ADMIN"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
```

- [ ] **Step 7: Add `.with(adminJwt())` to every now-protected request in existing tests**

Rule: in the five files below, every `mvc.perform(...)` whose path starts with `/api/v1/admin` or `/test-errors` gets `.with(adminJwt())` as the **first** chained call on the request builder. Requests to public paths (e.g. `get("/api/v1/categories/cakes")`, `get("/api/v1/products")`) are left untouched — they prove public access still works.

Transformation pattern (example from `CategoryApiTest`):

```java
// before
mvc.perform(post("/api/v1/admin/categories")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}"))

// after
mvc.perform(post("/api/v1/admin/categories")
                .with(adminJwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"" + name + "\"}"))
```

Locate every call site with:

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
grep -rn "api/v1/admin\|test-errors" src/test/java/com/artisan/crust/controller src/test/java/com/artisan/crust/exception
```

Files and expected site counts (verify the grep output matches before editing):
- `controller/CategoryApiTest.java` — 6 sites
- `controller/ProductApiTest.java` — 6 sites
- `controller/ProductImageApiTest.java` — 4 sites
- `controller/UploadControllerTest.java` — 2 sites
- `exception/GlobalExceptionHandlerTest.java` — 4 sites (paths under `/test-errors`, now behind `anyRequest().authenticated()`)

- [ ] **Step 8: Run the new test, then the full suite**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=SecurityRulesTest
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test
```
Expected: SecurityRulesTest PASS (7 tests); then the **entire suite green** — if any catalog/upload/exception test fails with 401/403, a call site in Step 7 was missed.

- [ ] **Step 9: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/config/SecurityConfig.java backend/src/main/java/com/artisan/crust/exception backend/src/test
git commit -m "feat(auth): secure admin namespace with JWT RBAC"
```

---

## Task 5: `GET /api/v1/auth/me`

**Files:**
- Modify: `backend/src/main/java/com/artisan/crust/service/AuthService.java` (add `currentUser`)
- Modify: `backend/src/main/java/com/artisan/crust/controller/AuthController.java` (add `/me`)
- Modify: `backend/src/test/java/com/artisan/crust/controller/AuthApiTest.java` (add 4 tests)

**Interfaces:**
- Consumes: resource-server JWT parsing (Task 4) — `/me` is under `anyRequest().authenticated()`, so a valid Bearer token is required; the `Jwt` principal carries `sub` = user id.
- Produces: `AuthService.currentUser(Jwt jwt): UserResponse` (throws `InvalidCredentialsException` → 401 if the user row is gone); `GET /api/v1/auth/me` → 200 `UserResponse`.

- [ ] **Step 1: Add the failing tests to `AuthApiTest`**

Append inside the class:

```java
    @Test
    void meReturnsCurrentUser() throws Exception {
        String body = register("me@x.com", "password123");
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.token");
        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("me@x.com"))
                .andExpect(jsonPath("$.fullName").value("Test User"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void meWithoutTokenReturns401ApiError() throws Exception {
        mvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void meWithGarbageTokenReturns401() throws Exception {
        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meForDeletedUserReturns401() throws Exception {
        String body = register("gone@x.com", "password123");
        String token = com.jayway.jsonpath.JsonPath.read(body, "$.token");
        users.deleteAll();
        mvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
```

- [ ] **Step 2: Run the tests to verify they fail**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AuthApiTest
```
Expected: FAIL — `meReturnsCurrentUser` and `meForDeletedUserReturns401` get 404 (no mapping for `GET /api/v1/auth/me`); the two negative tests may already pass.

- [ ] **Step 3: Add `currentUser` to `AuthService`**

Add this method (after `login`) plus the import `org.springframework.security.oauth2.jwt.Jwt`:

```java
    @Transactional(readOnly = true)
    public UserResponse currentUser(Jwt jwt) {
        Long id = Long.valueOf(jwt.getSubject());
        return users.findById(id)
                .map(UserResponse::from)
                .orElseThrow(InvalidCredentialsException::new);
    }
```

- [ ] **Step 4: Add `/me` to `AuthController`**

Add this method plus imports `com.artisan.crust.dto.UserResponse`, `org.springframework.security.core.annotation.AuthenticationPrincipal`, `org.springframework.security.oauth2.jwt.Jwt`:

```java
    @GetMapping("/me")
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return authService.currentUser(jwt);
    }
```

- [ ] **Step 5: Run the tests to verify they pass**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AuthApiTest
```
Expected: PASS (13 tests).

- [ ] **Step 6: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/service/AuthService.java backend/src/main/java/com/artisan/crust/controller/AuthController.java backend/src/test/java/com/artisan/crust/controller/AuthApiTest.java
git commit -m "feat(auth): add /auth/me endpoint"
```

---

## Task 6: Env-based bootstrap admin

**Files:**
- Modify: `backend/src/main/resources/application.yml` (add `admin.bootstrap.*`)
- Create: `backend/src/main/java/com/artisan/crust/config/AdminBootstrapProperties.java`
- Create: `backend/src/main/java/com/artisan/crust/config/AdminBootstrap.java`
- Modify: `backend/src/main/java/com/artisan/crust/config/JwtConfig.java` (register the new properties record)
- Test: `backend/src/test/java/com/artisan/crust/config/AdminBootstrapTest.java`

**Interfaces:**
- Consumes: `UserRepository` (Task 3), `PasswordEncoder` bean (Task 3), `AuthService.normalize(String)` (Task 3).
- Produces: `AdminBootstrapProperties(String email, String password)`; `AdminBootstrap implements ApplicationRunner` with constructor `(UserRepository, PasswordEncoder, AdminBootstrapProperties)` — creates or promotes the configured admin at startup; no-op when unset.

- [ ] **Step 1: Add bootstrap config to `application.yml`**

Append under the existing `security:` block's sibling level (root level, after `security:`):

```yaml
admin:
  bootstrap:
    # When both are set, an ADMIN user is created (or an existing user promoted) at startup.
    email: ${ADMIN_EMAIL:}
    password: ${ADMIN_PASSWORD:}
```

- [ ] **Step 2: Write the failing test**

`backend/src/test/java/com/artisan/crust/config/AdminBootstrapTest.java` (constructs the runner directly so no extra Spring context is spun up):

```java
package com.artisan.crust.config;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBootstrapTest extends AbstractIntegrationTest {

    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    private void run(String email, String password) throws Exception {
        new AdminBootstrap(users, passwordEncoder, new AdminBootstrapProperties(email, password))
                .run(new DefaultApplicationArguments());
    }

    @Test
    void createsAdminWhenConfiguredAndMissing() throws Exception {
        run("Boss@Artisan.test", "supersecret1");

        User admin = users.findByEmail("boss@artisan.test").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isEnabled()).isTrue();
        assertThat(passwordEncoder.matches("supersecret1", admin.getPasswordHash())).isTrue();
    }

    @Test
    void promotesExistingUserWithoutTouchingPassword() throws Exception {
        User existing = new User();
        existing.setEmail("promo@artisan.test");
        existing.setPasswordHash(passwordEncoder.encode("originalpw1"));
        existing.setRole(Role.CUSTOMER);
        users.save(existing);

        run("promo@artisan.test", "differentpw1");

        User promoted = users.findByEmail("promo@artisan.test").orElseThrow();
        assertThat(promoted.getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwordEncoder.matches("originalpw1", promoted.getPasswordHash())).isTrue();
    }

    @Test
    void noOpWhenUnset() throws Exception {
        run("", "");
        run(null, null);
        assertThat(users.count()).isZero();
    }

    @Test
    void idempotentWhenAdminAlreadyExists() throws Exception {
        run("boss@artisan.test", "supersecret1");
        run("boss@artisan.test", "supersecret1");
        assertThat(users.count()).isEqualTo(1);
    }
}
```

- [ ] **Step 3: Run the test to verify it fails**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AdminBootstrapTest
```
Expected: FAIL — compile error (`AdminBootstrap`, `AdminBootstrapProperties` don't exist).

- [ ] **Step 4: Create `AdminBootstrapProperties`**

```java
package com.artisan.crust.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "admin.bootstrap")
public record AdminBootstrapProperties(String email, String password) {

    public boolean configured() {
        return email != null && !email.isBlank() && password != null && !password.isBlank();
    }
}
```

- [ ] **Step 5: Register it in `JwtConfig`**

Change the annotation on `JwtConfig` from:

```java
@EnableConfigurationProperties(JwtProperties.class)
```

to:

```java
@EnableConfigurationProperties({JwtProperties.class, AdminBootstrapProperties.class})
```

- [ ] **Step 6: Create `AdminBootstrap`**

```java
package com.artisan.crust.config;

import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.UserRepository;
import com.artisan.crust.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates (or promotes) the bootstrap ADMIN account at startup when
 * ADMIN_EMAIL / ADMIN_PASSWORD are configured. No-op otherwise, so tests and
 * plain local runs are unaffected. An existing user's password is never touched.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AdminBootstrapProperties props;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
                          AdminBootstrapProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.configured()) {
            return;
        }
        String email = AuthService.normalize(props.email());
        users.findByEmail(email).ifPresentOrElse(existing -> {
            if (existing.getRole() != Role.ADMIN) {
                existing.setRole(Role.ADMIN);
                users.save(existing);
                log.info("Bootstrap: promoted existing user {} to ADMIN", email);
            }
        }, () -> {
            User admin = new User();
            admin.setEmail(email);
            admin.setPasswordHash(passwordEncoder.encode(props.password()));
            admin.setFullName("Administrator");
            admin.setRole(Role.ADMIN);
            users.save(admin);
            log.info("Bootstrap: created ADMIN user {}", email);
        });
    }
}
```

- [ ] **Step 7: Run the test to verify it passes**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=AdminBootstrapTest
```
Expected: PASS (4 tests).

- [ ] **Step 8: Run the full suite**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel/backend
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test
```
Expected: PASS — entire suite green (previous 43 + ~26 new).

- [ ] **Step 9: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/resources/application.yml backend/src/main/java/com/artisan/crust/config backend/src/test/java/com/artisan/crust/config
git commit -m "feat(auth): add env-based bootstrap admin"
```

---

## Self-Review

**Spec coverage:**
- PRD v1.1 pass (all 9 bullet items from spec Part 1) → Task 1. ✓
- HS256 JWT via oauth2-resource-server, 24h expiry, `sub`/`email`/`role` claims → Task 2. ✓
- Register/login with BCrypt, email normalization both directions, 409 duplicate, generic 401 (unknown/wrong-password/disabled) → Task 3. ✓
- Admin lockdown (ADMIN/STAFF), public reads + Swagger + health open, 401/403 as ApiError, existing-test breakage handled in the same task → Task 4. ✓
- `/me` incl. deleted-user 401 → Task 5. ✓
- Env bootstrap admin (create-or-promote, password untouched, no-op unset) → Task 6. ✓
- No schema changes → enforced in Global Constraints; no migration tasks exist. ✓

**Placeholder scan:** Step 7 of Task 4 is a mechanical transformation (exact pattern + grep to enumerate all 22 sites + per-file counts + full-suite backstop) rather than 22 repeated code blocks — intentional, verified by Task 4 Step 8.

**Type consistency:** `TokenService(JwtEncoder, JwtProperties)` matches Task 2 test construction; `AdminBootstrap(UserRepository, PasswordEncoder, AdminBootstrapProperties)` matches Task 6 test; `AuthService.normalize` is `public static` because `AdminBootstrap` (Task 6) calls it; `adminJwt()` defined in Task 4 Step 6 before use in Step 7; `AuthResponse.expiresInSeconds` = 86400 consistent between yml (`24h`) and tests.
