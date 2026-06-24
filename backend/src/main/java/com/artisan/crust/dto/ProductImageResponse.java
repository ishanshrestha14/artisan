package com.artisan.crust.dto;

import com.artisan.crust.entity.ProductImage;

import java.time.Instant;

public record ProductImageResponse(
        Long id, String url, String altText, int sortOrder, boolean primary, Instant createdAt) {

    public static ProductImageResponse from(ProductImage img) {
        return new ProductImageResponse(img.getId(), img.getUrl(), img.getAltText(),
                img.getSortOrder(), img.isPrimary(), img.getCreatedAt());
    }
}
