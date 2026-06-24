package com.artisan.crust.service;

import com.artisan.crust.dto.CategoryRequest;
import com.artisan.crust.dto.CategoryResponse;
import com.artisan.crust.dto.PagedResponse;
import com.artisan.crust.entity.Category;
import com.artisan.crust.exception.ResourceNotFoundException;
import com.artisan.crust.repository.CategoryRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

    private final CategoryRepository repo;
    private final SlugService slugService;

    public CategoryService(CategoryRepository repo, SlugService slugService) {
        this.repo = repo;
        this.slugService = slugService;
    }

    @Transactional
    public CategoryResponse create(CategoryRequest req) {
        Category c = new Category();
        c.setName(req.name());
        c.setSlug(slugService.generateUnique(req.name(), repo::existsBySlug));
        c.setDescription(req.description());
        c.setImageUrl(req.imageUrl());
        c.setActive(req.active() == null || req.active());
        return CategoryResponse.from(repo.save(c));
    }

    @Transactional
    public CategoryResponse update(Long id, CategoryRequest req) {
        Category c = repo.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Category", id));
        c.setName(req.name());                 // slug intentionally not changed
        c.setDescription(req.description());
        c.setImageUrl(req.imageUrl());
        if (req.active() != null) {
            c.setActive(req.active());
        }
        return CategoryResponse.from(repo.save(c));
    }

    @Transactional
    public void softDelete(Long id) {
        Category c = repo.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Category", id));
        c.setActive(false);
        repo.save(c);
    }

    @Transactional(readOnly = true)
    public CategoryResponse getActiveBySlug(String slug) {
        return repo.findBySlugAndActiveTrue(slug)
                .map(CategoryResponse::from)
                .orElseThrow(() -> ResourceNotFoundException.of("Category", slug));
    }

    @Transactional(readOnly = true)
    public PagedResponse<CategoryResponse> listActive(Pageable pageable) {
        return PagedResponse.from(repo.findByActiveTrue(pageable).map(CategoryResponse::from));
    }

    @Transactional(readOnly = true)
    public PagedResponse<CategoryResponse> listAll(Pageable pageable) {
        return PagedResponse.from(repo.findAll(pageable).map(CategoryResponse::from));
    }
}
