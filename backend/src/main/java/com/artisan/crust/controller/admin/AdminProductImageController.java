package com.artisan.crust.controller.admin;

import com.artisan.crust.dto.ProductImageRequest;
import com.artisan.crust.dto.ProductImageResponse;
import com.artisan.crust.service.ProductImageService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/products/{productId}/images")
public class AdminProductImageController {

    private final ProductImageService service;

    public AdminProductImageController(ProductImageService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageResponse add(@PathVariable Long productId, @Valid @RequestBody ProductImageRequest req) {
        return service.addImage(productId, req);
    }

    @PutMapping("/{imageId}")
    public ProductImageResponse update(@PathVariable Long productId, @PathVariable Long imageId,
                                       @Valid @RequestBody ProductImageRequest req) {
        return service.updateImage(productId, imageId, req);
    }

    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long productId, @PathVariable Long imageId) {
        service.deleteImage(productId, imageId);
    }
}
