package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.CatalogDtos.PagedResponse;
import com.roxilear.ecommerce.dto.CatalogDtos.ProductResponse;
import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.entity.Order;
import com.roxilear.ecommerce.entity.OrderStatus;
import com.roxilear.ecommerce.entity.Role;
import com.roxilear.ecommerce.entity.User;
import com.roxilear.ecommerce.exception.BadRequestException;
import com.roxilear.ecommerce.exception.ResourceNotFoundException;
import com.roxilear.ecommerce.repository.*;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class AdminService {

    private static final int LOW_STOCK_THRESHOLD = 10;

    private final OrderRepository orderRepository;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderService orderService;
    private final ProductService productService;

    public AdminService(
            OrderRepository orderRepository,
            UserRepository userRepository,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            OrderService orderService,
            ProductService productService) {
        this.orderRepository = orderRepository;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.orderService = orderService;
        this.productService = productService;
    }

    @Transactional(readOnly = true)
    public AdminDashboardResponse getDashboardSummary() {
        BigDecimal totalRevenue = orderRepository.sumTotalRevenueExcluding(OrderStatus.CANCELLED);
        long totalOrders = orderRepository.count();
        long totalCustomers = userRepository.countByRole(Role.ROLE_CUSTOMER);
        long totalProducts = productRepository.countByActiveTrue();
        long totalCategories = categoryRepository.count();
        long lowStockCount = productRepository.countByStockQuantityLessThanEqualAndActiveTrue(LOW_STOCK_THRESHOLD);

        Map<String, Long> statusBreakdown = new LinkedHashMap<>();
        for (OrderStatus status : OrderStatus.values()) {
            statusBreakdown.put(status.name(), 0L);
        }
        for (Object[] row : orderRepository.countOrdersByStatus()) {
            OrderStatus status = (OrderStatus) row[0];
            Long count = (Long) row[1];
            statusBreakdown.put(status.name(), count);
        }

        List<OrderResponse> recentOrders = orderRepository.findTop6ByOrderByCreatedAtDesc().stream()
                .map(order -> orderRepository.findWithDetailsById(order.getId()).orElse(order))
                .map(orderService::toOrderResponse)
                .toList();

        List<ProductResponse> lowStockProducts = productRepository
                .findTop5ByActiveTrueAndStockQuantityLessThanEqualOrderByStockQuantityAsc(LOW_STOCK_THRESHOLD)
                .stream()
                .map(productService::toResponse)
                .toList();

        return new AdminDashboardResponse(
                totalRevenue,
                totalOrders,
                totalCustomers,
                totalProducts,
                totalCategories,
                lowStockCount,
                statusBreakdown,
                recentOrders,
                lowStockProducts
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<CustomerSummaryResponse> getCustomers(String search, int page, int size) {
        Page<User> users = userRepository.searchByRole(
                Role.ROLE_CUSTOMER,
                search,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        Map<Long, long[]> orderCounts = new HashMap<>();
        Map<Long, BigDecimal> totalSpents = new HashMap<>();
        for (Object[] row : orderRepository.summarizeOrdersPerCustomer()) {
            Long customerId = (Long) row[0];
            long count = ((Number) row[1]).longValue();
            BigDecimal spent = (BigDecimal) row[2];
            orderCounts.put(customerId, new long[]{count});
            totalSpents.put(customerId, spent);
        }

        List<CustomerSummaryResponse> content = users.getContent().stream()
                .map(u -> new CustomerSummaryResponse(
                        u.getId(),
                        u.getFullName(),
                        u.getEmail(),
                        u.getPhone(),
                        u.getAddress(),
                        u.getCity(),
                        u.getPostalCode(),
                        u.isActive(),
                        orderCounts.getOrDefault(u.getId(), new long[]{0L})[0],
                        totalSpents.getOrDefault(u.getId(), BigDecimal.ZERO),
                        u.getCreatedAt()
                ))
                .toList();

        return new PagedResponse<>(
                content,
                users.getNumber(),
                users.getSize(),
                users.getTotalElements(),
                users.getTotalPages(),
                users.isLast()
        );
    }

    @Transactional
    public CustomerSummaryResponse updateCustomerActiveStatus(Long customerId, boolean active) {
        User user = userRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));
        if (user.getRole() != Role.ROLE_CUSTOMER) {
            throw new BadRequestException("Cannot change status of non-customer accounts here");
        }
        user.setActive(active);
        User saved = userRepository.save(user);

        long count = 0;
        BigDecimal spent = BigDecimal.ZERO;
        for (Object[] row : orderRepository.summarizeOrdersPerCustomer()) {
            if (saved.getId().equals(row[0])) {
                count = ((Number) row[1]).longValue();
                spent = (BigDecimal) row[2];
                break;
            }
        }

        return new CustomerSummaryResponse(
                saved.getId(),
                saved.getFullName(),
                saved.getEmail(),
                saved.getPhone(),
                saved.getAddress(),
                saved.getCity(),
                saved.getPostalCode(),
                saved.isActive(),
                count,
                spent,
                saved.getCreatedAt()
        );
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> getAllOrders(String search, OrderStatus status, int page, int size) {
        Specification<Order> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("orderNumber")), pattern),
                        cb.like(cb.lower(root.get("shippingName")), pattern),
                        cb.like(cb.lower(root.get("user").get("fullName")), pattern),
                        cb.like(cb.lower(root.get("user").get("email")), pattern)
                ));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Order> orders = orderRepository.findAll(
                spec,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        List<OrderResponse> content = orders.getContent().stream()
                .map(order -> orderRepository.findWithDetailsById(order.getId()).orElse(order))
                .map(orderService::toOrderResponse)
                .toList();

        return new PagedResponse<>(
                content,
                orders.getNumber(),
                orders.getSize(),
                orders.getTotalElements(),
                orders.getTotalPages(),
                orders.isLast()
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrderById(Long orderId) {
        Order order = orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));
        return orderService.toOrderResponse(order);
    }

    @Transactional
    public OrderResponse updateOrderStatus(Long orderId, UpdateOrderStatusRequest request) {
        Order order = orderRepository.findWithDetailsById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found"));

        OrderStatus previous = order.getStatus();
        OrderStatus next = request.status();

        if (previous == OrderStatus.CANCELLED && next != OrderStatus.CANCELLED) {
            throw new BadRequestException("Cancelled orders cannot be reopened");
        }

        if (next == OrderStatus.CANCELLED && previous != OrderStatus.CANCELLED) {
            orderService.restoreStock(order);
        }

        order.setStatus(next);
        if (request.trackingNumber() != null && !request.trackingNumber().isBlank()) {
            order.setTrackingNumber(request.trackingNumber().trim());
        } else if (next == OrderStatus.SHIPPED && (order.getTrackingNumber() == null || order.getTrackingNumber().isBlank())) {
            order.setTrackingNumber("TRK-" + order.getOrderNumber().replace("ORD-", ""));
        }

        if (next == OrderStatus.DELIVERED && "PENDING_COD".equals(order.getPaymentStatus())) {
            order.setPaymentStatus("PAID");
        }

        String note = (request.note() != null && !request.note().isBlank())
                ? request.note().trim()
                : "Status updated to " + next.name() + " by admin";
        order.addStatusHistory(next, note);

        return orderService.toOrderResponse(orderRepository.save(order));
    }
}
