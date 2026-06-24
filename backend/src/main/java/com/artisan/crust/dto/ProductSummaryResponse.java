package com.artisan.crust.dto;

import com.artisan.crust.entity.Product;

import java.math.BigDecimal;

public record ProductSummaryResponse(
        Long id,
        String slug,
        String name,
        BigDecimal price,
        String currency,
        String primaryImageUrl,
        String categoryName,
        boolean active) {

    public static ProductSummaryResponse from(Product p, String primaryImageUrl) {
        return new ProductSummaryResponse(p.getId(), p.getSlug(), p.getName(), p.getPrice(),
                p.getCurrency(), primaryImageUrl, p.getCategory().getName(), p.isActive());
    }
}
