package com.roxilear.ecommerce.repository;

import com.roxilear.ecommerce.entity.Order;
import com.roxilear.ecommerce.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long>, JpaSpecificationExecutor<Order> {

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findByOrderNumber(String orderNumber);

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findByRazorpayOrderId(String razorpayOrderId);

    @EntityGraph(attributePaths = {"items", "user"})
    Optional<Order> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"items"})
    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT COALESCE(SUM(o.totalAmount), 0) FROM Order o WHERE o.status <> :excludedStatus")
    BigDecimal sumTotalRevenueExcluding(@Param("excludedStatus") OrderStatus excludedStatus);

    @Query("SELECT o.status, COUNT(o) FROM Order o GROUP BY o.status")
    List<Object[]> countOrdersByStatus();

    @Query("SELECT o.user.id, COUNT(o), COALESCE(SUM(CASE WHEN o.status <> com.roxilear.ecommerce.entity.OrderStatus.CANCELLED THEN o.totalAmount ELSE 0 END), 0) FROM Order o GROUP BY o.user.id")
    List<Object[]> summarizeOrdersPerCustomer();

    List<Order> findTop6ByOrderByCreatedAtDesc();
}
