package com.artisan.crust.service;

import com.artisan.crust.dto.ProductImageRequest;
import com.artisan.crust.dto.ProductImageResponse;
import com.artisan.crust.entity.Product;
import com.artisan.crust.entity.ProductImage;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.ProductImageRepository;
import com.artisan.crust.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductImageService {

    private final ProductRepository products;
    private final ProductImageRepository images;

    public ProductImageService(ProductRepository products, ProductImageRepository images) {
        this.products = products;
        this.images = images;
    }

    @Transactional
    public ProductImageResponse addImage(Long productId, ProductImageRequest req) {
        Product product = products.findById(productId)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", productId));
        if (req.primary()) {
            clearExistingPrimary(productId);
        }
        ProductImage img = new ProductImage();
        img.setProduct(product);
        img.setUrl(req.url());
        img.setAltText(req.altText());
        img.setSortOrder(req.sortOrder());
        img.setPrimary(req.primary());
        return ProductImageResponse.from(images.save(img));
    }

    @Transactional
    public ProductImageResponse updateImage(Long productId, Long imageId, ProductImageRequest req) {
        ProductImage img = requireImageOfProduct(productId, imageId);
        if (req.primary() && !img.isPrimary()) {
            clearExistingPrimary(productId);
        }
        img.setUrl(req.url());
        img.setAltText(req.altText());
        img.setSortOrder(req.sortOrder());
        img.setPrimary(req.primary());
        return ProductImageResponse.from(images.save(img));
    }

    @Transactional
    public void deleteImage(Long productId, Long imageId) {
        ProductImage img = requireImageOfProduct(productId, imageId);
        images.delete(img);
    }

    private void clearExistingPrimary(Long productId) {
        images.findByProductIdAndPrimaryTrue(productId).ifPresent(existing -> {
            existing.setPrimary(false);
            images.saveAndFlush(existing);   // flush before a new primary to satisfy the partial-unique index
        });
    }

    private ProductImage requireImageOfProduct(Long productId, Long imageId) {
        ProductImage img = images.findById(imageId)
                .orElseThrow(() -> ResourceNotFoundException.of("ProductImage", imageId));
        if (!img.getProduct().getId().equals(productId)) {
            throw ResourceNotFoundException.of("ProductImage", imageId);
        }
        return img;
    }
}
