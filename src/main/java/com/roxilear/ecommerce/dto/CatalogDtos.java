package com.roxilear.ecommerce.dto;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public class CatalogDtos {

    public record CategoryRequest(
            @NotBlank(message = "Category name is required")
            @Size(min = 2, max = 100)
            String name,

            @Size(max = 120)
            String slug,

            @Size(max = 500)
            String description,

            @Size(max = 500)
            String imageUrl,

            Boolean active
    ) {}

    public record CategoryResponse(
            Long id,
            String name,
            String slug,
            String description,
            String imageUrl,
            boolean active,
            long productCount,
            LocalDateTime createdAt
    ) {}

    public record ProductRequest(
            @NotBlank(message = "Product name is required")
            @Size(min = 2, max = 160)
            String name,

            @NotBlank(message = "SKU is required")
            @Size(min = 2, max = 60)
            String sku,

            @Size(max = 100)
            String brand,

            String description,

            @NotNull(message = "Price is required")
            @DecimalMin(value = "0.01", message = "Price must be greater than 0")
            BigDecimal price,

            @DecimalMin(value = "0.01", message = "Compare-at price must be greater than 0")
            BigDecimal compareAtPrice,

            @NotNull(message = "Stock quantity is required")
            @Min(value = 0, message = "Stock quantity cannot be negative")
            Integer stockQuantity,

            @Size(max = 600)
            String imageUrl,

            @NotNull(message = "Category ID is required")
            Long categoryId,

            Boolean featured,
            Boolean active
    ) {}

    public record ProductResponse(
            Long id,
            String name,
            String sku,
            String brand,
            String description,
            BigDecimal price,
            BigDecimal compareAtPrice,
            Integer stockQuantity,
            String imageUrl,
            boolean featured,
            boolean active,
            Long categoryId,
            String categoryName,
            String categorySlug,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    public record PagedResponse<T>(
            List<T> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean last
    ) {}
}
