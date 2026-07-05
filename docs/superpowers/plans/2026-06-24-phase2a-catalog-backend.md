# Phase 2A: Catalog Backend Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Build the REST catalog backend (public read + admin write) over the Phase 1 entities: categories, products, product images, and direct-to-R2 presigned image uploads.

**Architecture:** Layered Controller→Service→Repository with DTOs at the boundary (entities never leave the service layer). Built as vertical slices in dependency order: cross-cutting infra (errors, paging) → slug util → R2 presign → category → product → product images. TDD with Testcontainers/MockMvc integration tests against real Postgres, and a real `S3Presigner` (dummy creds) for presign unit tests.

**Tech Stack:** Java 21, Spring Boot 3.5.15, Spring Web/Data JPA/Validation, PostgreSQL 16, Flyway, AWS SDK v2 (`s3` presigner, R2-compatible), Lombok, Testcontainers, JUnit 5, AssertJ, MockMvc.

## Global Constraints

- Java 21 only. All Maven commands run **from `backend/`** prefixed with `JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home`, using `./mvnw`.
- Package root `com.artisan.crust`. New code in subpackages `dto`, `exception`, `repository`, `service`, `controller`, `controller.admin`, `config`.
- **Rule 1:** Never expose JPA entities over HTTP — request/response bodies are DTOs only.
- **Rule 2:** Image uploads go direct to R2 via presigned URLs; backend only generates the URL + object key and stores URL strings. It never proxies bytes.
- **Rule 3:** All list endpoints take Spring `Pageable` and return `PagedResponse<T>`.
- **Rule 4:** Global error handling via `@RestControllerAdvice` producing `ApiError`.
- **Rule 5:** Slugs auto-generated from names with collision suffixing (`name`, `name-1`, `name-2`, …), global-unique per table, immutable on rename.
- Soft delete: DELETE sets `is_active=false`; public endpoints return active rows only; admin sees all.
- URL namespaces: public read `/api/v1/...`; admin write `/api/v1/admin/...`. All open for now (existing `SecurityConfig` already permits all + disables CSRF — no change needed).
- Hibernate stays `ddl-auto=validate`; **no schema changes** in 2A. If a column seems missing, stop and surface it — do not add migrations ad hoc.
- Commit messages: **no AI/Claude attribution** of any kind. Plain messages. Git author already configured.
- Branch: `feat/phase2a-catalog-backend`.

Allowed image content types (presign): `image/jpeg`→`jpg`, `image/png`→`png`, `image/webp`→`webp`.

---

## File Structure

```
backend/src/main/java/com/artisan/crust/
  dto/        PagedResponse, CategoryRequest, CategoryResponse,
              ProductRequest, ProductSummaryResponse, ProductDetailResponse,
              ProductImageRequest, ProductImageResponse, PresignRequest, PresignResponse
  exception/  ApiError, ResourceNotFoundException, GlobalExceptionHandler
  config/     R2Properties, StorageConfig
  repository/ CategoryRepository, ProductRepository, ProductSpecifications, ProductImageRepository
  service/    SlugService, StorageService, CategoryService, ProductService, ProductImageService
  controller/ CategoryController, ProductController
  controller/admin/ AdminCategoryController, AdminProductController,
                    AdminProductImageController, UploadController
```

Mapping is done via static `from(...)` factory methods on the response records (keeps mapping beside the DTO; no separate mapper layer).

---

## Task 1: Error handling + PagedResponse

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/exception/ResourceNotFoundException.java`
- Create: `backend/src/main/java/com/artisan/crust/exception/ApiError.java`
- Create: `backend/src/main/java/com/artisan/crust/exception/GlobalExceptionHandler.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/PagedResponse.java`
- Create (test only): `backend/src/test/java/com/artisan/crust/exception/ExceptionHandlingTestController.java`
- Test: `backend/src/test/java/com/artisan/crust/exception/GlobalExceptionHandlerTest.java`

**Interfaces:**
- Produces:
  - `ResourceNotFoundException extends RuntimeException` with `ResourceNotFoundException(String message)` and static `of(String resource, Object id)`.
  - `ApiError(Instant timestamp, int status, String error, String message, String path, List<ApiError.FieldError> fieldErrors)` with nested `record FieldError(String field, String message)`.
  - `GlobalExceptionHandler` (`@RestControllerAdvice`) mapping exceptions → `ResponseEntity<ApiError>`.
  - `PagedResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages, boolean first, boolean last)` with static `from(Page<T>)`.

- [x] **Step 1: Write the failing test** (controller + handler)

`ExceptionHandlingTestController.java` (test sources — exercises the handler without needing catalog endpoints):

```java
package com.artisan.crust.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/test-errors")
class ExceptionHandlingTestController {

    record Body(@NotBlank String name) {}

    @GetMapping("/not-found")
    String notFound() {
        throw ResourceNotFoundException.of("Category", 99);
    }

    @PostMapping("/validate")
    String validate(@Valid @RequestBody Body body) {
        return body.name();
    }

    @GetMapping("/bad-arg")
    String badArg() {
        throw new IllegalArgumentException("bad input");
    }
}
```

`GlobalExceptionHandlerTest.java`:

```java
package com.artisan.crust.exception;

import com.artisan.crust.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class GlobalExceptionHandlerTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void notFoundReturns404ApiError() throws Exception {
        mvc.perform(get("/test-errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Category not found: 99"))
                .andExpect(jsonPath("$.path").value("/test-errors/not-found"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void validationReturns400WithFieldErrors() throws Exception {
        mvc.perform(post("/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"))
                .andExpect(jsonPath("$.fieldErrors[0].message").exists());
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        mvc.perform(post("/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void illegalArgumentReturns400() throws Exception {
        mvc.perform(get("/test-errors/bad-arg"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("bad input"));
    }
}
```

- [x] **Step 2: Run the test to verify it fails**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=GlobalExceptionHandlerTest
```
Expected: FAIL — compile error (`ResourceNotFoundException`, `ApiError`, handler don't exist).

- [x] **Step 3: Create `ResourceNotFoundException`**

```java
package com.artisan.crust.exception;

public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }

    public static ResourceNotFoundException of(String resource, Object id) {
        return new ResourceNotFoundException(resource + " not found: " + id);
    }
}
```

- [x] **Step 4: Create `ApiError`**

```java
package com.artisan.crust.exception;

import java.time.Instant;
import java.util.List;

public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    public record FieldError(String field, String message) {}
}
```

- [x] **Step 5: Create `GlobalExceptionHandler`**

```java
package com.artisan.crust.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiError> handleNotFound(ResourceNotFoundException ex, HttpServletRequest req) {
        return build(HttpStatus.NOT_FOUND, ex.getMessage(), req, List.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest req) {
        List<ApiError.FieldError> fields = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ApiError.FieldError(fe.getField(), fe.getDefaultMessage()))
                .toList();
        return build(HttpStatus.BAD_REQUEST, "Validation failed", req, fields);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, "Malformed request body", req, List.of());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleIllegalArg(IllegalArgumentException ex, HttpServletRequest req) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), req, List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleConflict(DataIntegrityViolationException ex, HttpServletRequest req) {
        return build(HttpStatus.CONFLICT, "Data integrity violation", req, List.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex, HttpServletRequest req) {
        return build(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error", req, List.of());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message,
                                           HttpServletRequest req, List<ApiError.FieldError> fields) {
        ApiError body = new ApiError(Instant.now(), status.value(), status.getReasonPhrase(),
                message, req.getRequestURI(), fields);
        return ResponseEntity.status(status).body(body);
    }
}
```

- [x] **Step 6: Create `PagedResponse`**

```java
package com.artisan.crust.dto;

import org.springframework.data.domain.Page;

import java.util.List;

public record PagedResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last) {

    public static <T> PagedResponse<T> from(Page<T> p) {
        return new PagedResponse<>(p.getContent(), p.getNumber(), p.getSize(),
                p.getTotalElements(), p.getTotalPages(), p.isFirst(), p.isLast());
    }
}
```

- [x] **Step 7: Run the test to verify it passes**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=GlobalExceptionHandlerTest
```
Expected: PASS (4 tests).

- [x] **Step 8: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/exception backend/src/main/java/com/artisan/crust/dto/PagedResponse.java backend/src/test/java/com/artisan/crust/exception
git commit -m "feat(api): add global exception handler, ApiError, PagedResponse"
```

---

## Task 2: SlugService

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/service/SlugService.java`
- Test: `backend/src/test/java/com/artisan/crust/service/SlugServiceTest.java`

**Interfaces:**
- Produces `SlugService` (`@Service`):
  - `String slugify(String name)`
  - `String generateUnique(String name, java.util.function.Predicate<String> slugExists)` — slugifies then suffixes `-1`, `-2`, … until `slugExists` returns false.

- [x] **Step 1: Write the failing test** (pure unit, no Spring)

`SlugServiceTest.java`:

```java
package com.artisan.crust.service;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SlugServiceTest {

    private final SlugService service = new SlugService();

    @Test
    void slugifyLowercasesAndHyphenates() {
        assertThat(service.slugify("Chocolate Cake")).isEqualTo("chocolate-cake");
    }

    @Test
    void slugifyStripsPunctuationAndCollapsesDashes() {
        assertThat(service.slugify("  Crème Brûlée!! (Special)  ")).isEqualTo("creme-brulee-special");
    }

    @Test
    void slugifyFallsBackForEmptyResult() {
        assertThat(service.slugify("!!!")).isEqualTo("item");
    }

    @Test
    void generateUniqueReturnsBaseWhenFree() {
        assertThat(service.generateUnique("Chocolate Cake", s -> false)).isEqualTo("chocolate-cake");
    }

    @Test
    void generateUniqueSuffixesOnCollision() {
        Set<String> taken = Set.of("chocolate-cake", "chocolate-cake-1");
        assertThat(service.generateUnique("Chocolate Cake", taken::contains)).isEqualTo("chocolate-cake-2");
    }
}
```

- [x] **Step 2: Run the test to verify it fails**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=SlugServiceTest
```
Expected: FAIL — `SlugService` does not exist.

- [x] **Step 3: Create `SlugService`**

```java
package com.artisan.crust.service;

import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Service
public class SlugService {

    private static final Pattern NON_LATIN = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASHES = Pattern.compile("(^-+)|(-+$)");

    public String slugify(String name) {
        if (name == null) {
            return "item";
        }
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");           // strip accents
        String slug = NON_LATIN.matcher(normalized.toLowerCase()).replaceAll("-");
        slug = EDGE_DASHES.matcher(slug).replaceAll("");
        return slug.isEmpty() ? "item" : slug;
    }

    public String generateUnique(String name, Predicate<String> slugExists) {
        String base = slugify(name);
        if (!slugExists.test(base)) {
            return base;
        }
        int i = 1;
        while (slugExists.test(base + "-" + i)) {
            i++;
        }
        return base + "-" + i;
    }
}
```

- [x] **Step 4: Run the test to verify it passes**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=SlugServiceTest
```
Expected: PASS (5 tests).

- [x] **Step 5: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/service/SlugService.java backend/src/test/java/com/artisan/crust/service/SlugServiceTest.java
git commit -m "feat(catalog): add SlugService with collision-safe slug generation"
```

---

## Task 3: R2 presign (config + StorageService + upload endpoint)

**Files:**
- Modify: `backend/pom.xml` (add AWS SDK BOM + `s3`)
- Modify: `backend/src/main/resources/application.yml` (add `r2.*`)
- Create: `backend/src/main/java/com/artisan/crust/config/R2Properties.java`
- Create: `backend/src/main/java/com/artisan/crust/config/StorageConfig.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/PresignRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/PresignResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/service/StorageService.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/admin/UploadController.java`
- Test: `backend/src/test/java/com/artisan/crust/service/StorageServiceTest.java`
- Test: `backend/src/test/java/com/artisan/crust/controller/UploadControllerTest.java`

**Interfaces:**
- Produces:
  - `R2Properties` (`@ConfigurationProperties("r2")`): `endpoint, region, accessKey, secretKey, bucket, publicBaseUrl` (all `String`).
  - `S3Presigner` bean.
  - `PresignRequest(@NotBlank String contentType, String originalFileName)`.
  - `PresignResponse(String objectKey, String uploadUrl, String publicUrl, long expiresInSeconds)`.
  - `StorageService.presignUpload(PresignRequest) -> PresignResponse` (throws `IllegalArgumentException` on disallowed content type).

- [x] **Step 1: Add AWS SDK to `backend/pom.xml`**

Add a `<dependencyManagement>` block (place it directly before `<dependencies>`):

```xml
	<dependencyManagement>
		<dependencies>
			<dependency>
				<groupId>software.amazon.awssdk</groupId>
				<artifactId>bom</artifactId>
				<version>2.31.6</version>
				<type>pom</type>
				<scope>import</scope>
			</dependency>
		</dependencies>
	</dependencyManagement>
```

And add this dependency inside `<dependencies>`:

```xml
		<dependency>
			<groupId>software.amazon.awssdk</groupId>
			<artifactId>s3</artifactId>
		</dependency>
```

- [x] **Step 2: Add R2 config to `application.yml`**

Append at the root level (dummy defaults let the context start in tests/local; presigning is local):

```yaml
r2:
  endpoint: ${R2_ENDPOINT:https://example-account.r2.cloudflarestorage.com}
  region: ${R2_REGION:auto}
  access-key: ${R2_ACCESS_KEY:test-access-key}
  secret-key: ${R2_SECRET_KEY:test-secret-key}
  bucket: ${R2_BUCKET:artisan-crust-dev}
  public-base-url: ${R2_PUBLIC_BASE_URL:https://cdn.example.com}
```

- [x] **Step 3: Write the failing tests**

`StorageServiceTest.java`:

```java
package com.artisan.crust.service;

import com.artisan.crust.config.R2Properties;
import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StorageServiceTest {

    private final R2Properties props = new R2Properties(
            "https://acct.r2.cloudflarestorage.com", "auto",
            "akey", "skey", "test-bucket", "https://cdn.example.com");

    private final S3Presigner presigner = S3Presigner.builder()
            .region(Region.of(props.region()))
            .endpointOverride(URI.create(props.endpoint()))
            .credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(props.accessKey(), props.secretKey())))
            .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
            .build();

    private final StorageService service = new StorageService(presigner, props);

    @Test
    void presignProducesUploadUrlPublicUrlAndKey() {
        PresignResponse res = service.presignUpload(new PresignRequest("image/png", "cake.png"));

        assertThat(res.objectKey()).startsWith("products/").endsWith(".png");
        assertThat(res.publicUrl()).isEqualTo("https://cdn.example.com/" + res.objectKey());
        assertThat(res.uploadUrl())
                .contains("test-bucket")
                .contains(res.objectKey())
                .contains("X-Amz-Signature")
                .contains("X-Amz-Expires");
        assertThat(res.expiresInSeconds()).isEqualTo(300);
    }

    @Test
    void presignRejectsDisallowedContentType() {
        assertThatThrownBy(() -> service.presignUpload(new PresignRequest("application/pdf", "x.pdf")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
```

`UploadControllerTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class UploadControllerTest extends AbstractIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void presignEndpointReturnsUrls() throws Exception {
        mvc.perform(post("/api/v1/admin/uploads/presign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"image/jpeg\",\"originalFileName\":\"a.jpg\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectKey").exists())
                .andExpect(jsonPath("$.uploadUrl").exists())
                .andExpect(jsonPath("$.publicUrl").exists())
                .andExpect(jsonPath("$.expiresInSeconds").value(300));
    }

    @Test
    void presignRejectsBadContentTypeWith400() throws Exception {
        mvc.perform(post("/api/v1/admin/uploads/presign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contentType\":\"application/pdf\"}"))
                .andExpect(status().isBadRequest());
    }
}
```

- [x] **Step 4: Run the tests to verify they fail**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=StorageServiceTest,UploadControllerTest
```
Expected: FAIL — config/DTOs/service/controller don't exist.

- [x] **Step 5: Create `R2Properties`**

```java
package com.artisan.crust.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "r2")
public record R2Properties(
        String endpoint,
        String region,
        String accessKey,
        String secretKey,
        String bucket,
        String publicBaseUrl) {
}
```

- [x] **Step 6: Create `StorageConfig`**

```java
package com.artisan.crust.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

@Configuration
@EnableConfigurationProperties(R2Properties.class)
public class StorageConfig {

    @Bean
    public S3Presigner s3Presigner(R2Properties props) {
        return S3Presigner.builder()
                .region(Region.of(props.region()))
                .endpointOverride(URI.create(props.endpoint()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(props.accessKey(), props.secretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }
}
```

- [x] **Step 7: Create `PresignRequest` and `PresignResponse`**

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;

public record PresignRequest(@NotBlank String contentType, String originalFileName) {}
```

```java
package com.artisan.crust.dto;

public record PresignResponse(String objectKey, String uploadUrl, String publicUrl, long expiresInSeconds) {}
```

- [x] **Step 8: Create `StorageService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.config.R2Properties;
import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

@Service
public class StorageService {

    private static final long EXPIRY_SECONDS = 300;
    private static final Map<String, String> ALLOWED = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp");

    private final S3Presigner presigner;
    private final R2Properties props;

    public StorageService(S3Presigner presigner, R2Properties props) {
        this.presigner = presigner;
        this.props = props;
    }

    public PresignResponse presignUpload(PresignRequest request) {
        String ext = ALLOWED.get(request.contentType());
        if (ext == null) {
            throw new IllegalArgumentException("Unsupported content type: " + request.contentType());
        }
        String objectKey = "products/" + UUID.randomUUID() + "." + ext;

        PutObjectRequest put = PutObjectRequest.builder()
                .bucket(props.bucket())
                .key(objectKey)
                .contentType(request.contentType())
                .build();

        PresignedPutObjectRequest presigned = presigner.presignPutObject(
                PutObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofSeconds(EXPIRY_SECONDS))
                        .putObjectRequest(put)
                        .build());

        String publicUrl = props.publicBaseUrl() + "/" + objectKey;
        return new PresignResponse(objectKey, presigned.url().toString(), publicUrl, EXPIRY_SECONDS);
    }
}
```

- [x] **Step 9: Create `UploadController`**

```java
package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.PresignRequest;
import com.artisan.crust.dto.PresignResponse;
import com.artisan.crust.service.StorageService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/uploads")
public class UploadController {

    private final StorageService storageService;

    public UploadController(StorageService storageService) {
        this.storageService = storageService;
    }

    @PostMapping("/presign")
    public PresignResponse presign(@Valid @RequestBody PresignRequest request) {
        return storageService.presignUpload(request);
    }
}
```

- [x] **Step 10: Run the tests to verify they pass**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=StorageServiceTest,UploadControllerTest
```
Expected: PASS (4 tests).

- [x] **Step 11: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/pom.xml backend/src/main/resources/application.yml backend/src/main/java/com/artisan/crust/config backend/src/main/java/com/artisan/crust/dto/Presign*.java backend/src/main/java/com/artisan/crust/service/StorageService.java backend/src/main/java/com/artisan/crust/controller/admin/UploadController.java backend/src/test/java/com/artisan/crust/service/StorageServiceTest.java backend/src/test/java/com/artisan/crust/controller/UploadControllerTest.java
git commit -m "feat(catalog): add R2 presigned upload endpoint"
```

---

## Task 4: Category vertical slice

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/repository/CategoryRepository.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/CategoryRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/CategoryResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/service/CategoryService.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/CategoryController.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/admin/AdminCategoryController.java`
- Test: `backend/src/test/java/com/artisan/crust/controller/CategoryApiTest.java`

**Interfaces:**
- Consumes: `SlugService`, `PagedResponse`, `ResourceNotFoundException`.
- Produces:
  - `CategoryRepository extends JpaRepository<Category, Long>`: `boolean existsBySlug(String)`, `Optional<Category> findBySlugAndActiveTrue(String)`, `Page<Category> findByActiveTrue(Pageable)`.
  - `CategoryRequest(@NotBlank String name, String description, String imageUrl, Boolean active)`.
  - `CategoryResponse(Long id, String name, String slug, String description, String imageUrl, boolean active, Instant createdAt, Instant updatedAt)` + static `from(Category)`.
  - `CategoryService`: `create`, `update(Long,…)`, `softDelete(Long)`, `getActiveBySlug(String)`, `listActive(Pageable)`, `listAll(Pageable)`.

- [x] **Step 1: Write the failing test**

`CategoryApiTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.repository.CategoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class CategoryApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;

    @BeforeEach
    void clean() {
        categories.deleteAll();
    }

    private String create(String name) throws Exception {
        return mvc.perform(post("/api/v1/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void createGeneratesSlugAndReturns201() throws Exception {
        mvc.perform(post("/api/v1/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sourdough Breads\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("sourdough-breads"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void duplicateNameGetsSuffixedSlug() throws Exception {
        create("Pastries");
        mvc.perform(post("/api/v1/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Pastries\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("pastries-1"));
    }

    @Test
    void blankNameReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/categories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
    }

    @Test
    void publicGetBySlugReturnsActiveCategory() throws Exception {
        create("Cakes");
        mvc.perform(get("/api/v1/categories/cakes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Cakes"));
    }

    @Test
    void softDeleteHidesFromPublicButKeepsInAdminList() throws Exception {
        String body = create("Cookies");
        long id = com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);

        mvc.perform(delete("/api/v1/admin/categories/" + id)).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/categories/cookies")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/categories")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/categories")).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void getUnknownSlugReturns404() throws Exception {
        mvc.perform(get("/api/v1/categories/nope")).andExpect(status().isNotFound());
    }
}
```

- [x] **Step 2: Run the test to verify it fails**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=CategoryApiTest
```
Expected: FAIL — repository/DTOs/service/controllers don't exist.

- [x] **Step 3: Create `CategoryRepository`**

```java
package com.artisan.crust.repository;

import com.artisan.crust.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsBySlug(String slug);

    Optional<Category> findBySlugAndActiveTrue(String slug);

    Page<Category> findByActiveTrue(Pageable pageable);
}
```

- [x] **Step 4: Create `CategoryRequest` and `CategoryResponse`**

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;

public record CategoryRequest(
        @NotBlank String name,
        String description,
        String imageUrl,
        Boolean active) {
}
```

```java
package com.artisan.crust.dto;

import com.artisan.crust.entity.Category;

import java.time.Instant;

public record CategoryResponse(
        Long id,
        String name,
        String slug,
        String description,
        String imageUrl,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static CategoryResponse from(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                c.getImageUrl(), c.isActive(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
```

- [x] **Step 5: Create `CategoryService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.dto.CategoryRequest;
import com.artisan.crust.dto.CategoryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.entity.Category;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.CategoryRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository repo;
    private final SlugService slugService;

    public CategoryService(CategoryRepository repo, SlugService slugService) {
        this.repo = repo;
        this.slugService = slugService;
    }

    @Transactional
    public CategoryResponse create(CategoryRequest req) {
        Category c = new Category();
        c.setName(req.name());
        c.setSlug(slugService.generateUnique(req.name(), repo::existsBySlug));
        c.setDescription(req.description());
        c.setImageUrl(req.imageUrl());
        c.setActive(req.active() == null || req.active());
        return CategoryResponse.from(repo.save(c));
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest req) {
        Category c = repo.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Category", id));
        c.setName(req.name());                 // slug intentionally not changed
        c.setDescription(req.description());
        c.setImageUrl(req.imageUrl());
        if (req.active() != null) {
            c.setActive(req.active());
        }
        return CategoryResponse.from(repo.save(c));
    }

    @Transactional
    public void softDelete(Long id) {
        Category c = repo.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Category", id));
        c.setActive(false);
        repo.save(c);
    }

    @Transactional(readOnly = true)
    public CategoryResponse getActiveBySlug(String slug) {
        return repo.findBySlugAndActiveTrue(slug)
                .map(CategoryResponse::from)
                .orElseThrow(() -> ResourceNotFoundException.of("Category", slug));
    }

    @Transactional(readOnly = true)
    public PagedResponse<CategoryResponse> listActive(Pageable pageable) {
        return PagedResponse.from(repo.findByActiveTrue(pageable).map(CategoryResponse::from));
    }

    @Transactional(readOnly = true)
    public PagedResponse<CategoryResponse> listAll(Pageable pageable) {
        return PagedResponse.from(repo.findAll(pageable).map(CategoryResponse::from));
    }
}
```

- [x] **Step 6: Create `CategoryController` (public)**

```java
package com.artisan.crust.controller;

import com.artisan.crust.dto.CategoryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.service.CategoryService;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<CategoryResponse> list(Pageable pageable) {
        return service.listActive(pageable);
    }

    @GetMapping("/{slug}")
    public CategoryResponse getBySlug(@PathVariable String slug) {
        return service.getActiveBySlug(slug);
    }
}
```

- [x] **Step 7: Create `AdminCategoryController`**

```java
package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.CategoryRequest;
import com.artisan.crust.dto.CategoryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/categories")
public class AdminCategoryController {

    private final CategoryService service;

    public AdminCategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<CategoryResponse> list(Pageable pageable) {
        return service.listAll(pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse create(@Valid @RequestBody CategoryRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public CategoryResponse update(@PathVariable Long id, @Valid @RequestBody CategoryRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.softDelete(id);
    }
}
```

- [x] **Step 8: Run the test to verify it passes**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=CategoryApiTest
```
Expected: PASS (7 tests).

- [x] **Step 9: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/repository/CategoryRepository.java backend/src/main/java/com/artisan/crust/dto/Category*.java backend/src/main/java/com/artisan/crust/service/CategoryService.java backend/src/main/java/com/artisan/crust/controller/CategoryController.java backend/src/main/java/com/artisan/crust/controller/admin/AdminCategoryController.java backend/src/test/java/com/artisan/crust/controller/CategoryApiTest.java
git commit -m "feat(catalog): add category CRUD (public read + admin write, soft delete)"
```

---

## Task 5: Product vertical slice (read images for summary/detail)

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/repository/ProductRepository.java`
- Create: `backend/src/main/java/com/artisan/crust/repository/ProductSpecifications.java`
- Create: `backend/src/main/java/com/artisan/crust/repository/ProductImageRepository.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/ProductRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/ProductSummaryResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/ProductDetailResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/dto/ProductImageResponse.java`
- Create: `backend/src/main/java/com/artisan/crust/service/ProductService.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/ProductController.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/admin/AdminProductController.java`
- Test: `backend/src/test/java/com/artisan/crust/controller/ProductApiTest.java`

**Interfaces:**
- Consumes: `SlugService`, `CategoryRepository`, `PagedResponse`, `ResourceNotFoundException`.
- Produces:
  - `ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product>`: `boolean existsBySlug(String)`, `Optional<Product> findBySlugAndActiveTrue(String)`.
  - `ProductSpecifications` static: `active()`, `categoryId(Long)`, `categorySlug(String)`, `nameContains(String)` → `Specification<Product>`.
  - `ProductImageRepository extends JpaRepository<ProductImage, Long>`: `List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(Long)`, `List<ProductImage> findByProductIdInAndPrimaryTrue(Collection<Long>)`.
  - `ProductImageResponse(Long id, String url, String altText, int sortOrder, boolean primary, Instant createdAt)` + `from(ProductImage)`.
  - `ProductRequest(...)`, `ProductSummaryResponse(...)`, `ProductDetailResponse(...)`.
  - `ProductService`: `create`, `update`, `softDelete`, `getActiveDetailBySlug`, `listPublic(categorySlug, q, Pageable)`, `listAdmin(categoryId, q, Pageable)`.

- [x] **Step 1: Write the failing test**

`ProductApiTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class ProductApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;

    private long categoryId;

    @BeforeEach
    void setup() {
        products.deleteAll();
        categories.deleteAll();
        Category c = new Category();
        c.setName("Breads");
        c.setSlug("breads");
        categoryId = categories.save(c).getId();
    }

    private String createProduct(String name, String price) throws Exception {
        return mvc.perform(post("/api/v1/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"price\":" + price
                                + ",\"categoryId\":" + categoryId + ",\"stockQuantity\":5}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void createGeneratesSlugAndDefaultsCurrency() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Country Loaf\",\"price\":450.00,\"categoryId\":"
                                + categoryId + ",\"stockQuantity\":10}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("country-loaf"))
                .andExpect(jsonPath("$.currency").value("NPR"));
    }

    @Test
    void createWithUnknownCategoryReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":1.00,\"categoryId\":99999,\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativePriceReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"price\":-1,\"categoryId\":" + categoryId + ",\"stockQuantity\":1}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicDetailBySlugReturnsCategoryAndImages() throws Exception {
        createProduct("Baguette", "200.00");
        mvc.perform(get("/api/v1/products/baguette"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Baguette"))
                .andExpect(jsonPath("$.category.slug").value("breads"))
                .andExpect(jsonPath("$.images").isArray());
    }

    @Test
    void publicListSupportsSearchAndCategoryFilter() throws Exception {
        createProduct("Rye Bread", "300.00");
        createProduct("Olive Focaccia", "350.00");

        mvc.perform(get("/api/v1/products").param("q", "rye"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Rye Bread"));

        mvc.perform(get("/api/v1/products").param("categorySlug", "breads"))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void softDeletedProductHiddenFromPublicListAndDetail() throws Exception {
        String body = createProduct("Pretzel", "120.00");
        long id = com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);

        mvc.perform(delete("/api/v1/admin/products/" + id)).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/products/pretzel")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/products")).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/admin/products")).andExpect(jsonPath("$.totalElements").value(1));
    }
}
```

- [x] **Step 2: Run the test to verify it fails**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=ProductApiTest
```
Expected: FAIL — product layer doesn't exist.

- [x] **Step 3: Create repositories**

`ProductRepository.java`:

```java
package com.artisan.crust.repository;

import com.artisan.crust.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {

    boolean existsBySlug(String slug);

    Optional<Product> findBySlugAndActiveTrue(String slug);
}
```

`ProductImageRepository.java`:

```java
package com.artisan.crust.repository;

import com.artisan.crust.entity.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(Long productId);

    List<ProductImage> findByProductIdInAndPrimaryTrue(Collection<Long> productIds);

    Optional<ProductImage> findByProductIdAndPrimaryTrue(Long productId);
}
```

`ProductSpecifications.java`:

```java
package com.artisan.crust.repository;

import com.artisan.crust.entity.Product;
import org.springframework.data.jpa.domain.Specification;

public final class ProductSpecifications {

    private ProductSpecifications() {}

    public static Specification<Product> active() {
        return (root, query, cb) -> cb.isTrue(root.get("active"));
    }

    public static Specification<Product> categoryId(Long categoryId) {
        return (root, query, cb) -> cb.equal(root.get("category").get("id"), categoryId);
    }

    public static Specification<Product> categorySlug(String slug) {
        return (root, query, cb) -> cb.equal(root.get("category").get("slug"), slug);
    }

    public static Specification<Product> nameContains(String term) {
        return (root, query, cb) ->
                cb.like(cb.lower(root.get("name")), "%" + term.toLowerCase() + "%");
    }
}
```

- [x] **Step 4: Create the product DTOs**

`ProductImageResponse.java`:

```java
package com.artisan.crust.dto;

import com.artisan.crust.entity.ProductImage;

import java.time.Instant;

public record ProductImageResponse(
        Long id, String url, String altText, int sortOrder, boolean primary, Instant createdAt) {

    public static ProductImageResponse from(ProductImage img) {
        return new ProductImageResponse(img.getId(), img.getUrl(), img.getAltText(),
                img.getSortOrder(), img.isPrimary(), img.getCreatedAt());
    }
}
```

`ProductRequest.java`:

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record ProductRequest(
        @NotBlank String name,
        String description,
        @NotNull @DecimalMin("0.0") BigDecimal price,
        @Size(min = 3, max = 3) String currency,
        @NotNull Long categoryId,
        @Min(0) int stockQuantity,
        String ingredients,
        String allergens,
        Boolean active) {
}
```

`ProductSummaryResponse.java`:

```java
package com.artisan.crust.dto;

import com.artisan.crust.entity.Product;

import java.math.BigDecimal;

public record ProductSummaryResponse(
        Long id,
        String slug,
        String name,
        BigDecimal price,
        String currency,
        String primaryImageUrl,
        String categoryName,
        boolean active) {

    public static ProductSummaryResponse from(Product p, String primaryImageUrl) {
        return new ProductSummaryResponse(p.getId(), p.getSlug(), p.getName(), p.getPrice(),
                p.getCurrency(), primaryImageUrl, p.getCategory().getName(), p.isActive());
    }
}
```

`ProductDetailResponse.java`:

```java
package com.artisan.crust.dto;

import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductDetailResponse(
        Long id,
        String slug,
        String name,
        String description,
        BigDecimal price,
        String currency,
        int stockQuantity,
        String ingredients,
        String allergens,
        boolean active,
        CategoryResponse category,
        List<ProductImageResponse> images,
        Instant createdAt,
        Instant updatedAt) {

    public static ProductDetailResponse from(Product p, List<ProductImage> images) {
        return new ProductDetailResponse(p.getId(), p.getSlug(), p.getName(), p.getDescription(),
                p.getPrice(), p.getCurrency(), p.getStockQuantity(), p.getIngredients(),
                p.getAllergens(), p.isActive(), CategoryResponse.from(p.getCategory()),
                images.stream().map(ProductImageResponse::from).toList(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
```

- [x] **Step 5: Create `ProductService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.dto.*;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.ProductSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final ProductImageRepository images;
    private final SlugService slugService;

    public ProductService(ProductRepository products, CategoryRepository categories,
                          ProductImageRepository images, SlugService slugService) {
        this.products = products;
        this.categories = categories;
        this.images = images;
        this.slugService = slugService;
    }

    @Transactional
    public ProductDetailResponse create(ProductRequest req) {
        Product p = new Product();
        p.setName(req.name());
        p.setSlug(slugService.generateUnique(req.name(), products::existsBySlug));
        applyWritableFields(p, req);
        p.setCategory(requireCategory(req.categoryId()));
        Product saved = products.save(p);
        return ProductDetailResponse.from(saved, List.of());
    }

    @Transactional
    public ProductDetailResponse update(Long id, ProductRequest req) {
        Product p = products.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
        p.setName(req.name());                 // slug unchanged
        applyWritableFields(p, req);
        p.setCategory(requireCategory(req.categoryId()));
        Product saved = products.save(p);
        return ProductDetailResponse.from(saved, images.findByProductIdOrderBySortOrderAscIdAsc(id));
    }

    @Transactional
    public void softDelete(Long id) {
        Product p = products.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
        p.setActive(false);
        products.save(p);
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getActiveDetailBySlug(String slug) {
        Product p = products.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", slug));
        return ProductDetailResponse.from(p, images.findByProductIdOrderBySortOrderAscIdAsc(p.getId()));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductSummaryResponse> listPublic(String categorySlug, String q, Pageable pageable) {
        Specification<Product> spec = ProductSpecifications.active();
        if (StringUtils.hasText(categorySlug)) {
            spec = spec.and(ProductSpecifications.categorySlug(categorySlug));
        }
        if (StringUtils.hasText(q)) {
            spec = spec.and(ProductSpecifications.nameContains(q));
        }
        return toSummaryPage(products.findAll(spec, pageable));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductSummaryResponse> listAdmin(Long categoryId, String q, Pageable pageable) {
        Specification<Product> spec = Specification.allOf();
        if (categoryId != null) {
            spec = spec.and(ProductSpecifications.categoryId(categoryId));
        }
        if (StringUtils.hasText(q)) {
            spec = spec.and(ProductSpecifications.nameContains(q));
        }
        return toSummaryPage(products.findAll(spec, pageable));
    }

    private PagedResponse<ProductSummaryResponse> toSummaryPage(Page<Product> page) {
        List<Long> ids = page.getContent().stream().map(Product::getId).toList();
        Map<Long, String> primaryByProduct = ids.isEmpty() ? Map.of()
                : images.findByProductIdInAndPrimaryTrue(ids).stream()
                    .collect(Collectors.toMap(img -> img.getProduct().getId(), ProductImage::getUrl,
                            (a, b) -> a));
        return PagedResponse.from(page.map(p ->
                ProductSummaryResponse.from(p, primaryByProduct.get(p.getId()))));
    }

    private void applyWritableFields(Product p, ProductRequest req) {
        p.setDescription(req.description());
        p.setPrice(req.price());
        if (StringUtils.hasText(req.currency())) {
            p.setCurrency(req.currency());
        }
        p.setStockQuantity(req.stockQuantity());
        p.setIngredients(req.ingredients());
        p.setAllergens(req.allergens());
        if (req.active() != null) {
            p.setActive(req.active());
        }
    }

    private Category requireCategory(Long categoryId) {
        return categories.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown category: " + categoryId));
    }
}
```

- [x] **Step 6: Create `ProductController` (public)**

```java
package com.artisan.crust.controller;

import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.dto.ProductDetailResponse;
import com.artisan.crust.dto.ProductSummaryResponse;
import com.artisan.crust.service.ProductService;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<ProductSummaryResponse> list(
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        return service.listPublic(categorySlug, q, pageable);
    }

    @GetMapping("/{slug}")
    public ProductDetailResponse getBySlug(@PathVariable String slug) {
        return service.getActiveDetailBySlug(slug);
    }
}
```

- [x] **Step 7: Create `AdminProductController`**

```java
package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.dto.ProductDetailResponse;
import com.artisan.crust.dto.ProductRequest;
import com.artisan.crust.dto.ProductSummaryResponse;
import com.artisan.crust.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/products")
public class AdminProductController {

    private final ProductService service;

    public AdminProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<ProductSummaryResponse> list(
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        return service.listAdmin(categoryId, q, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductDetailResponse create(@Valid @RequestBody ProductRequest req) {
        return service.create(req);
    }

    @PutMapping("/{id}")
    public ProductDetailResponse update(@PathVariable Long id, @Valid @RequestBody ProductRequest req) {
        return service.update(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        service.softDelete(id);
    }
}
```

- [x] **Step 8: Run the test to verify it passes**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=ProductApiTest
```
Expected: PASS (6 tests).

- [x] **Step 9: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/repository/Product*.java backend/src/main/java/com/artisan/crust/dto/Product*.java backend/src/main/java/com/artisan/crust/service/ProductService.java backend/src/main/java/com/artisan/crust/controller/ProductController.java backend/src/main/java/com/artisan/crust/controller/admin/AdminProductController.java backend/src/test/java/com/artisan/crust/controller/ProductApiTest.java
git commit -m "feat(catalog): add product CRUD with filtering, search, and detail view"
```

---

## Task 6: Product image management

**Files:**
- Create: `backend/src/main/java/com/artisan/crust/dto/ProductImageRequest.java`
- Create: `backend/src/main/java/com/artisan/crust/service/ProductImageService.java`
- Create: `backend/src/main/java/com/artisan/crust/controller/admin/AdminProductImageController.java`
- Test: `backend/src/test/java/com/artisan/crust/controller/ProductImageApiTest.java`

**Interfaces:**
- Consumes: `ProductRepository`, `ProductImageRepository` (incl. `findByProductIdAndPrimaryTrue`), `ResourceNotFoundException`, `ProductImageResponse`.
- Produces:
  - `ProductImageRequest(@NotBlank String url, @Size(max=200) String altText, int sortOrder, boolean primary)`.
  - `ProductImageService`: `addImage(Long productId, ProductImageRequest)`, `updateImage(Long productId, Long imageId, ProductImageRequest)`, `deleteImage(Long productId, Long imageId)`, all returning/aware of `ProductImageResponse`.

- [x] **Step 1: Write the failing test**

`ProductImageApiTest.java`:

```java
package com.artisan.crust.controller;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc
class ProductImageApiTest extends AbstractIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired CategoryRepository categories;
    @Autowired ProductRepository products;
    @Autowired ProductImageRepository images;

    private long productId;

    @BeforeEach
    void setup() {
        images.deleteAll();
        products.deleteAll();
        categories.deleteAll();
        Category c = new Category();
        c.setName("Cakes");
        c.setSlug("cakes");
        c = categories.save(c);
        Product p = new Product();
        p.setName("Choco Cake");
        p.setSlug("choco-cake");
        p.setPrice(new BigDecimal("900.00"));
        p.setStockQuantity(3);
        p.setCategory(c);
        productId = products.save(p).getId();
    }

    private long addImage(boolean primary, String url) throws Exception {
        String body = mvc.perform(post("/api/v1/admin/products/" + productId + "/images")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"" + url + "\",\"primary\":" + primary + ",\"sortOrder\":0}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.parse(body).read("$.id", Integer.class);
    }

    @Test
    void addImageReturns201AndAppearsInProductDetail() throws Exception {
        addImage(true, "https://cdn.example.com/a.jpg");
        mvc.perform(get("/api/v1/products/choco-cake"))
                .andExpect(jsonPath("$.images.length()").value(1))
                .andExpect(jsonPath("$.images[0].primary").value(true));
    }

    @Test
    void settingNewPrimaryClearsPreviousPrimary() throws Exception {
        long first = addImage(true, "https://cdn.example.com/a.jpg");
        long second = addImage(true, "https://cdn.example.com/b.jpg");

        // exactly one primary remains, and it is the second image
        org.assertj.core.api.Assertions.assertThat(
                images.findByProductIdAndPrimaryTrue(productId).map(i -> i.getId()).orElse(-1L))
                .isEqualTo(second);
        org.assertj.core.api.Assertions.assertThat(images.findById(first).get().isPrimary()).isFalse();
    }

    @Test
    void deleteImageRemovesItFromDetail() throws Exception {
        long id = addImage(false, "https://cdn.example.com/a.jpg");
        mvc.perform(delete("/api/v1/admin/products/" + productId + "/images/" + id))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/products/choco-cake"))
                .andExpect(jsonPath("$.images.length()").value(0));
    }

    @Test
    void addImageToUnknownProductReturns404() throws Exception {
        mvc.perform(post("/api/v1/admin/products/99999/images")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://cdn.example.com/a.jpg\",\"sortOrder\":0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankUrlReturns400() throws Exception {
        mvc.perform(post("/api/v1/admin/products/" + productId + "/images")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\",\"sortOrder\":0}"))
                .andExpect(status().isBadRequest());
    }
}
```

- [x] **Step 2: Run the test to verify it fails**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=ProductImageApiTest
```
Expected: FAIL — image DTO/service/controller don't exist.

- [x] **Step 3: Create `ProductImageRequest`**

```java
package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProductImageRequest(
        @NotBlank String url,
        @Size(max = 200) String altText,
        int sortOrder,
        boolean primary) {
}
```

- [x] **Step 4: Create `ProductImageService`**

```java
package com.artisan.crust.service;

import com.artisan.crust.dto.ProductImageRequest;
import com.artisan.crust.dto.ProductImageResponse;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductImageService {

    private final ProductRepository products;
    private final ProductImageRepository images;

    public ProductImageService(ProductRepository products, ProductImageRepository images) {
        this.products = products;
        this.images = images;
    }

    @Transactional
    public ProductImageResponse addImage(Long productId, ProductImageRequest req) {
        Product product = products.findById(productId)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", productId));
        if (req.primary()) {
            clearExistingPrimary(productId);
        }
        ProductImage img = new ProductImage();
        img.setProduct(product);
        img.setUrl(req.url());
        img.setAltText(req.altText());
        img.setSortOrder(req.sortOrder());
        img.setPrimary(req.primary());
        return ProductImageResponse.from(images.save(img));
    }

    @Transactional
    public ProductImageResponse updateImage(Long productId, Long imageId, ProductImageRequest req) {
        ProductImage img = requireImageOfProduct(productId, imageId);
        if (req.primary() && !img.isPrimary()) {
            clearExistingPrimary(productId);
        }
        img.setUrl(req.url());
        img.setAltText(req.altText());
        img.setSortOrder(req.sortOrder());
        img.setPrimary(req.primary());
        return ProductImageResponse.from(images.save(img));
    }

    @Transactional
    public void deleteImage(Long productId, Long imageId) {
        ProductImage img = requireImageOfProduct(productId, imageId);
        images.delete(img);
    }

    private void clearExistingPrimary(Long productId) {
        images.findByProductIdAndPrimaryTrue(productId).ifPresent(existing -> {
            existing.setPrimary(false);
            images.saveAndFlush(existing);   // flush before a new primary to satisfy the partial-unique index
        });
    }

    private ProductImage requireImageOfProduct(Long productId, Long imageId) {
        ProductImage img = images.findById(imageId)
                .orElseThrow(() -> ResourceNotFoundException.of("ProductImage", imageId));
        if (!img.getProduct().getId().equals(productId)) {
            throw ResourceNotFoundException.of("ProductImage", imageId);
        }
        return img;
    }
}
```

- [x] **Step 5: Create `AdminProductImageController`**

```java
package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.ProductImageRequest;
import com.artisan.crust.dto.ProductImageResponse;
import com.artisan.crust.service.ProductImageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/products/{productId}/images")
public class AdminProductImageController {

    private final ProductImageService service;

    public AdminProductImageController(ProductImageService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageResponse add(@PathVariable Long productId, @Valid @RequestBody ProductImageRequest req) {
        return service.addImage(productId, req);
    }

    @PutMapping("/{imageId}")
    public ProductImageResponse update(@PathVariable Long productId, @PathVariable Long imageId,
                                       @Valid @RequestBody ProductImageRequest req) {
        return service.updateImage(productId, imageId, req);
    }

    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long productId, @PathVariable Long imageId) {
        service.deleteImage(productId, imageId);
    }
}
```

- [x] **Step 6: Run the test to verify it passes**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test -Dtest=ProductImageApiTest
```
Expected: PASS (5 tests).

- [x] **Step 7: Run the full suite**

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home ./mvnw test
```
Expected: PASS — all Phase 1 + Phase 2A tests green.

- [x] **Step 8: Commit**

```bash
cd /Users/ishanshrestha/projects/java/pumpernickel
git add backend/src/main/java/com/artisan/crust/dto/ProductImageRequest.java backend/src/main/java/com/artisan/crust/service/ProductImageService.java backend/src/main/java/com/artisan/crust/controller/admin/AdminProductImageController.java backend/src/test/java/com/artisan/crust/controller/ProductImageApiTest.java
git commit -m "feat(catalog): add product image management with primary-image switching"
```

---

## Self-Review

**Spec coverage:**
- Rule 1 (DTOs only) → all controllers consume/return DTOs; entities confined to services. ✓
- Rule 2 (presigned R2) → Task 3 (StorageService + UploadController), backend stores URL strings only. ✓
- Rule 3 (Pageable + PagedResponse) → category/product list endpoints + `PagedResponse`. ✓
- Rule 4 (`@RestControllerAdvice`) → Task 1 GlobalExceptionHandler. ✓
- Rule 5 (slug + collisions) → Task 2 SlugService; used on category/product create; immutable on update. ✓
- Soft delete + public/admin visibility → Task 4 & 5 (active filters, soft-delete tests). ✓
- Endpoint surface (spec §4) → categories (Task 4), products (Task 5), product images (Task 6), presign (Task 3). ✓
- DTO shapes (spec §5: summary vs detail, PagedResponse) → Task 5 & 1. ✓
- Primary-image ≤1 invariant (spec §7) → Task 6 `clearExistingPrimary` + saveAndFlush. ✓
- Error mappings (spec §9) → Task 1 handler (404/400/409/500). ✓
- Testing strategy (spec §11) → MockMvc integration tests, SlugService unit test, StorageService real-presigner test. ✓
- No schema changes (validate stays) → no migrations added. ✓

**Placeholder scan:** none — every step has concrete code/commands.

**Type consistency:** `ProductImage` boolean field is `primary` (`isPrimary()/setPrimary()`), matching repository `findByProductIdAndPrimaryTrue` / DTO `primary`. `ProductSummaryResponse.from(Product, String)` and `ProductDetailResponse.from(Product, List<ProductImage>)` signatures match their callers in `ProductService`. `CategoryResponse.from(Category)` used by both category and product-detail mappers. `PagedResponse.from(Page<T>)` used consistently. Repository method names match their `@Query`-free derived semantics against entity fields (`active`, `category.slug`, `sortOrder`, `product.id`).

**Note on `Specification.allOf()`/`Specification.anyOf()`:** these are the Spring Data JPA 3.2+ static combinators replacing deprecated `Specification.where(null)`. `ProductSpecifications.active().and(...)` chains are standard.
