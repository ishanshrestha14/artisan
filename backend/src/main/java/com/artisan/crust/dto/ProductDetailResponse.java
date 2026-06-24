package com.artisan.crust.dto;

import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductDetailResponse(
        Long id,
        String slug,
        String name,
        String description,
        BigDecimal price,
        String currency,
        int stockQuantity,
        String ingredients,
        String allergens,
        boolean active,
        CategoryResponse category,
        List<ProductImageResponse> images,
        Instant createdAt,
        Instant updatedAt) {

    public static ProductDetailResponse from(Product p, List<ProductImage> images) {
        return new ProductDetailResponse(p.getId(), p.getSlug(), p.getName(), p.getDescription(),
                p.getPrice(), p.getCurrency(), p.getStockQuantity(), p.getIngredients(),
                p.getAllergens(), p.isActive(), CategoryResponse.from(p.getCategory()),
                images.stream().map(ProductImageResponse::from).toList(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
