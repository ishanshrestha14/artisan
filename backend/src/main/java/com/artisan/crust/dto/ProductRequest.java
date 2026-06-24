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
