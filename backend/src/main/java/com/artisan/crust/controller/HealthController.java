package com.artisan.crust.controller;

import com.artisan.crust.dto.HealthResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Liveness endpoint for the skeleton. Returns 200 OK so we can confirm the
 * backend boots and the DB connection succeeds. No business logic here.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health", description = "Service health checks")
public class HealthController {

    @Operation(summary = "Liveness check", description = "Returns 200 OK when the service is up.")
    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(HealthResponse.up());
    }
}
