package com.artisan.crust.dto;

import com.artisan.crust.entity.Category;

import java.time.Instant;

public record CategoryResponse(
        Long id,
        String name,
        String slug,
        String description,
        String imageUrl,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static CategoryResponse from(Category c) {
        return new CategoryResponse(c.getId(), c.getName(), c.getSlug(), c.getDescription(),
                c.getImageUrl(), c.isActive(), c.getCreatedAt(), c.getUpdatedAt());
    }
}
