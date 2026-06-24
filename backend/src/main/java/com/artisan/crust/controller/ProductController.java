package com.artisan.crust.controller;

import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.dto.ProductDetailResponse;
import com.artisan.crust.dto.ProductSummaryResponse;
import com.artisan.crust.service.ProductService;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

    private final ProductService service;

    public ProductController(ProductService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<ProductSummaryResponse> list(
            @RequestParam(required = false) String categorySlug,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        return service.listPublic(categorySlug, q, pageable);
    }

    @GetMapping("/{slug}")
    public ProductDetailResponse getBySlug(@PathVariable String slug) {
        return service.getActiveDetailBySlug(slug);
    }
}
