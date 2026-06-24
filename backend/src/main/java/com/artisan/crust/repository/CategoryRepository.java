package com.artisan.crust.repository;

import com.artisan.crust.entity.Category;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    boolean existsBySlug(String slug);

    Optional<Category> findBySlugAndActiveTrue(String slug);

    Page<Category> findByActiveTrue(Pageable pageable);
}
