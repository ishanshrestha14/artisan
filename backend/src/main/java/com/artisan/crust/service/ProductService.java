package com.artisan.crust.service;

import com.artisan.crust.dto.*;
import com.artisan.crust.entity.Category;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.CategoryRepository;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import com.artisan.crust.repository.ProductSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ProductService {

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final ProductImageRepository images;
    private final SlugService slugService;

    public ProductService(ProductRepository products, CategoryRepository categories,
                          ProductImageRepository images, SlugService slugService) {
        this.products = products;
        this.categories = categories;
        this.images = images;
        this.slugService = slugService;
    }

    @Transactional
    public ProductDetailResponse create(ProductRequest req) {
        Product p = new Product();
        p.setName(req.name());
        p.setSlug(slugService.generateUnique(req.name(), products::existsBySlug));
        applyWritableFields(p, req);
        if (!StringUtils.hasText(p.getCurrency())) {
            p.setCurrency("NPR");
        }
        p.setCategory(requireCategory(req.categoryId()));
        Product saved = products.save(p);
        return ProductDetailResponse.from(saved, List.of());
    }

    @Transactional
    public ProductDetailResponse update(Long id, ProductRequest req) {
        Product p = products.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
        p.setName(req.name());
        applyWritableFields(p, req);
        p.setCategory(requireCategory(req.categoryId()));
        Product saved = products.save(p);
        return ProductDetailResponse.from(saved, images.findByProductIdOrderBySortOrderAscIdAsc(id));
    }

    @Transactional
    public void softDelete(Long id) {
        Product p = products.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Product", id));
        p.setActive(false);
        products.save(p);
    }

    @Transactional(readOnly = true)
    public ProductDetailResponse getActiveDetailBySlug(String slug) {
        Product p = products.findBySlugAndActiveTrue(slug)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", slug));
        return ProductDetailResponse.from(p, images.findByProductIdOrderBySortOrderAscIdAsc(p.getId()));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductSummaryResponse> listPublic(String categorySlug, String q, Pageable pageable) {
        Specification<Product> spec = ProductSpecifications.active();
        if (StringUtils.hasText(categorySlug)) {
            spec = spec.and(ProductSpecifications.categorySlug(categorySlug));
        }
        if (StringUtils.hasText(q)) {
            spec = spec.and(ProductSpecifications.nameContains(q));
        }
        return toSummaryPage(products.findAll(spec, pageable));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ProductSummaryResponse> listAdmin(Long categoryId, String q, Pageable pageable) {
        Specification<Product> spec = Specification.where(null);
        if (categoryId != null) {
            spec = spec.and(ProductSpecifications.categoryId(categoryId));
        }
        if (StringUtils.hasText(q)) {
            spec = spec.and(ProductSpecifications.nameContains(q));
        }
        return toSummaryPage(products.findAll(spec, pageable));
    }

    private PagedResponse<ProductSummaryResponse> toSummaryPage(Page<Product> page) {
        List<Long> ids = page.getContent().stream().map(Product::getId).toList();
        Map<Long, String> primaryByProduct = ids.isEmpty() ? Map.of()
                : images.findByProductIdInAndPrimaryTrue(ids).stream()
                    .collect(Collectors.toMap(img -> img.getProduct().getId(), ProductImage::getUrl,
                            (a, b) -> a));
        return PagedResponse.from(page.map(p ->
                ProductSummaryResponse.from(p, primaryByProduct.get(p.getId()))));
    }

    private void applyWritableFields(Product p, ProductRequest req) {
        p.setDescription(req.description());
        p.setPrice(req.price());
        if (StringUtils.hasText(req.currency())) {
            p.setCurrency(req.currency());
        }
        p.setStockQuantity(req.stockQuantity());
        p.setIngredients(req.ingredients());
        p.setAllergens(req.allergens());
        if (req.active() != null) {
            p.setActive(req.active());
        }
    }

    private Category requireCategory(Long categoryId) {
        return categories.findById(categoryId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown category: " + categoryId));
    }
}
