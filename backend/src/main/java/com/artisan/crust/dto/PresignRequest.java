package com.artisan.crust.dto;

import jakarta.validation.constraints.NotBlank;

public record PresignRequest(@NotBlank String contentType, String originalFileName) {}
