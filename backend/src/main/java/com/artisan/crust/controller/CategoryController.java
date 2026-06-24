package com.artisan.crust.controller;

import com.artisan.crust.dto.CategoryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.service.CategoryService;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService service;

    public CategoryController(CategoryService service) {
        this.service = service;
    }

    @GetMapping
    public PagedResponse<CategoryResponse> list(Pageable pageable) {
        return service.listActive(pageable);
    }

    @GetMapping("/{slug}")
    public CategoryResponse getBySlug(@PathVariable String slug) {
        return service.getActiveBySlug(slug);
    }
}
