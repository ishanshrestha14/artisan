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
