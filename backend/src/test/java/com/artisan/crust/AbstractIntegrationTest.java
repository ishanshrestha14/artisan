package com.artisan.crust;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Base for integration tests. Starts ONE Postgres 16 container per JVM (singleton
 * pattern) and points Spring at it. Flyway runs the real migrations on context start,
 * and Hibernate validates entities against the migrated schema.
 */
@SpringBootTest
public abstract class AbstractIntegrationTest {

    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("security.jwt.secret",
                () -> "integration-test-secret-0123456789abcdef0123456789abcdef");
    }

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
}
