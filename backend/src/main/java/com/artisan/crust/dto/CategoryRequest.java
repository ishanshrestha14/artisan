package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;

public record CategoryRequest(
        @NotBlank String name,
        String description,
        String imageUrl,
        Boolean active) {
}
