package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProductImageRequest(
        @NotBlank String url,
        @Size(max = 200) String altText,
        int sortOrder,
        boolean primary) {
}
