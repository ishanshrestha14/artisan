package com.artisan.crust.repository;

import com.artisan.crust.entity.ProductImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderBySortOrderAscIdAsc(Long productId);

    List<ProductImage> findByProductIdInAndPrimaryTrue(Collection<Long> productIds);

    Optional<ProductImage> findByProductIdAndPrimaryTrue(Long productId);
}
