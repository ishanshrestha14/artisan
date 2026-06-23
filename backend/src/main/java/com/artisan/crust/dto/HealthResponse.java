package com.artisan.crust.dto;

import java.time.Instant;

/**
 * Simple health check payload.
 * Placeholder DTO for the skeleton — domain DTOs are added after schema design.
 */
public record HealthResponse(String status, String service, Instant timestamp) {

    public static HealthResponse up() {
        return new HealthResponse("UP", "the-artisan-crust", Instant.now());
    }
}
