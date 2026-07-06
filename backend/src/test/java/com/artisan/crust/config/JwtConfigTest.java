package com.artisan.crust.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class JwtConfigTest {

    private final JwtConfig config = new JwtConfig();

    @Test
    void refusesBlankSecret() {
        assertThatThrownBy(() -> config.jwtEncoder(new JwtProperties("", Duration.ofHours(24))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT_SECRET is not set");
    }

    @Test
    void refusesShortSecret() {
        assertThatThrownBy(() -> config.jwtEncoder(new JwtProperties("too-short", Duration.ofHours(24))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void acceptsSecretOfAtLeast32Bytes() {
        assertThatCode(() -> config.jwtEncoder(
                new JwtProperties("0123456789abcdef0123456789abcdef", Duration.ofHours(24))))
                .doesNotThrowAnyException();
    }
}
