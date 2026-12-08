package com.roxilear.ecommerce.repository;

import com.roxilear.ecommerce.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    boolean existsBySkuIgnoreCase(String sku);
    long countByCategoryId(Long categoryId);
    long countByActiveTrue();
    long countByStockQuantityLessThanEqualAndActiveTrue(int threshold);
    List<Product> findTop5ByActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(int threshold);

    @Query("SELECT p.category.id, COUNT(p) FROM Product p WHERE p.active = true GROUP BY p.category.id")
    List<Object[]> countActiveProductsByCategory();

    @Query("SELECT p.category.id, COUNT(p) FROM Product p GROUP BY p.category.id")
    List<Object[]> countAllProductsByCategory();
}
