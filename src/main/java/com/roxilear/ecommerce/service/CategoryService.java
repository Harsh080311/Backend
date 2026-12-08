package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.CatalogDtos.CategoryRequest;
import com.roxilear.ecommerce.dto.CatalogDtos.CategoryResponse;
import com.roxilear.ecommerce.entity.Category;
import com.roxilear.ecommerce.exception.BadRequestException;
import com.roxilear.ecommerce.exception.ConflictException;
import com.roxilear.ecommerce.exception.ResourceNotFoundException;
import com.roxilear.ecommerce.repository.CategoryRepository;
import com.roxilear.ecommerce.repository.ProductRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
    }

    public List<CategoryResponse> getPublicCategories() {
        Map<Long, Long> counts = toCountMap(productRepository.countActiveProductsByCategory());
        return categoryRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    public List<CategoryResponse> getAllCategoriesAdmin() {
        Map<Long, Long> counts = toCountMap(productRepository.countAllProductsByCategory());
        return categoryRepository.findAllByOrderByNameAsc().stream()
                .map(c -> toResponse(c, counts.getOrDefault(c.getId(), 0L)))
                .toList();
    }

    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        String name = request.name().trim();
        String slug = buildSlug(request.slug(), name);

        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists: " + name);
        }
        if (categoryRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictException("Category slug already exists: " + slug);
        }

        Category category = new Category();
        category.setName(name);
        category.setSlug(slug);
        category.setDescription(request.description());
        category.setImageUrl(request.imageUrl());
        category.setActive(request.active() == null || request.active());

        Category saved = categoryRepository.save(category);
        return toResponse(saved, 0L);
    }

    @Transactional
    public CategoryResponse updateCategory(Long id, CategoryRequest request) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));

        String name = request.name().trim();
        String slug = buildSlug(request.slug(), name);

        categoryRepository.findBySlugIgnoreCase(slug).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new ConflictException("Another category already uses slug: " + slug);
            }
        });

        if (!category.getName().equalsIgnoreCase(name) && categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Category name already exists: " + name);
        }

        category.setName(name);
        category.setSlug(slug);
        category.setDescription(request.description());
        category.setImageUrl(request.imageUrl());
        if (request.active() != null) {
            category.setActive(request.active());
        }

        Category saved = categoryRepository.save(category);
        long count = productRepository.countByCategoryId(id);
        return toResponse(saved, count);
    }

    @Transactional
    public void deleteCategory(Long id) {
        Category category = categoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Category not found"));
        long count = productRepository.countByCategoryId(id);
        if (count > 0) {
            throw new BadRequestException("Cannot delete category while it still has " + count + " products. Reassign or remove them first.");
        }
        categoryRepository.delete(category);
    }

    private String buildSlug(String providedSlug, String name) {
        String source = (providedSlug != null && !providedSlug.isBlank()) ? providedSlug : name;
        String slug = source.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.isEmpty()) {
            throw new BadRequestException("Category slug could not be generated from name");
        }
        return slug;
    }

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }

    private CategoryResponse toResponse(Category c, long count) {
        return new CategoryResponse(
                c.getId(),
                c.getName(),
                c.getSlug(),
                c.getDescription(),
                c.getImageUrl(),
                c.isActive(),
                count,
                c.getCreatedAt()
        );
    }
}
