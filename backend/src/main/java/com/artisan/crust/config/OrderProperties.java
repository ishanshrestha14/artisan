package com.artisan.crust.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "orders")
public record OrderProperties(
        Duration reservationTtl,
        Duration sweepInterval) {
}
