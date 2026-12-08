package com.roxilear.ecommerce.controller;

import com.roxilear.ecommerce.dto.CatalogDtos.PagedResponse;
import com.roxilear.ecommerce.dto.CatalogDtos.ProductRequest;
import com.roxilear.ecommerce.dto.CatalogDtos.ProductResponse;
import com.roxilear.ecommerce.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/api/products")
    public ResponseEntity<PagedResponse<ProductResponse>> browseProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Boolean inStock,
            @RequestParam(required = false) Boolean featured,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size) {
        return ResponseEntity.ok(productService.searchProducts(
                q, category, categoryId, minPrice, maxPrice, inStock, featured, true, sort, page, size
        ));
    }

    @GetMapping("/api/products/{id}")
    public ResponseEntity<ProductResponse> getProductDetails(@PathVariable Long id) {
        return ResponseEntity.ok(productService.getPublicProductById(id));
    }

    @GetMapping("/api/admin/products")
    public ResponseEntity<PagedResponse<ProductResponse>> listAdminProducts(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "newest") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(productService.searchProducts(
                q, null, categoryId, null, null, null, null, active, sort, page, size
        ));
    }

    @GetMapping("/api/admin/products/{id}")
    public ResponseEntity<ProductResponse> getAdminProduct(@PathVariable Long id) {
        return ResponseEntity.ok(productService.getProductByIdAdmin(id));
    }

    @PostMapping("/api/admin/products")
    public ResponseEntity<ProductResponse> createProduct(@Valid @RequestBody ProductRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(productService.createProduct(request));
    }

    @PutMapping("/api/admin/products/{id}")
    public ResponseEntity<ProductResponse> updateProduct(
            @PathVariable Long id,
            @Valid @RequestBody ProductRequest request) {
        return ResponseEntity.ok(productService.updateProduct(id, request));
    }

    @DeleteMapping("/api/admin/products/{id}")
    public ResponseEntity<Map<String, Object>> deleteProduct(@PathVariable Long id) {
        boolean permanentlyDeleted = productService.deleteProduct(id);
        return ResponseEntity.ok(Map.of(
                "deleted", permanentlyDeleted,
                "message", permanentlyDeleted
                        ? "Product permanently deleted"
                        : "Product archived because it appears in existing orders"
        ));
    }
}
