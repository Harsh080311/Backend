package com.roxilear.ecommerce.dto;

import com.roxilear.ecommerce.entity.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class OrderDtos {

    public record AddCartItemRequest(
            @NotNull(message = "Product ID is required")
            Long productId,

            @NotNull(message = "Quantity is required")
            @Min(value = 1, message = "Quantity must be at least 1")
            @Max(value = 99, message = "Maximum 99 units per item")
            Integer quantity
    ) {}

    public record UpdateCartItemRequest(
            @NotNull(message = "Quantity is required")
            @Min(value = 0, message = "Quantity cannot be negative")
            @Max(value = 99, message = "Maximum 99 units per item")
            Integer quantity
    ) {}

    public record MergeCartRequest(
            @Valid
            List<AddCartItemRequest> items
    ) {}

    public record CartItemResponse(
            Long id,
            Long productId,
            String productName,
            String productSku,
            String brand,
            String imageUrl,
            BigDecimal unitPrice,
            Integer quantity,
            Integer availableStock,
            BigDecimal lineTotal,
            boolean inStock
    ) {}

    public record CartResponse(
            List<CartItemResponse> items,
            int totalItems,
            BigDecimal subtotal,
            BigDecimal estimatedShipping,
            BigDecimal estimatedTax,
            BigDecimal estimatedTotal
    ) {}

    public record PlaceOrderRequest(
            @NotBlank(message = "Recipient name is required")
            @Size(min = 2, max = 120)
            String shippingName,

            @NotBlank(message = "Phone number is required")
            @Size(min = 6, max = 30)
            String shippingPhone,

            @NotBlank(message = "Shipping address is required")
            @Size(min = 5, max = 400)
            String shippingAddress,

            @NotBlank(message = "City is required")
            @Size(min = 2, max = 100)
            String shippingCity,

            @NotBlank(message = "Postal code is required")
            @Size(min = 3, max = 20)
            String shippingPostalCode,

            @NotBlank(message = "Payment method is required")
            String paymentMethod,

            @Size(max = 500)
            String notes
    ) {}

    public record UpdateOrderStatusRequest(
            @NotNull(message = "Order status is required")
            OrderStatus status,

            @Size(max = 80)
            String trackingNumber,

            @Size(max = 255)
            String note
    ) {}

    public record OrderItemResponse(
            Long id,
            Long productId,
            String productName,
            String productSku,
            String productImageUrl,
            BigDecimal unitPrice,
            Integer quantity,
            BigDecimal lineTotal
    ) {}

    public record OrderStatusHistoryResponse(
            OrderStatus status,
            String note,
            LocalDateTime changedAt
    ) {}

    public record OrderResponse(
            Long id,
            String orderNumber,
            Long customerId,
            String customerName,
            String customerEmail,
            OrderStatus status,
            BigDecimal subtotal,
            BigDecimal shippingFee,
            BigDecimal taxAmount,
            BigDecimal totalAmount,
            String shippingName,
            String shippingPhone,
            String shippingAddress,
            String shippingCity,
            String shippingPostalCode,
            String paymentMethod,
            String paymentStatus,
            String razorpayOrderId,
            String razorpayPaymentId,
            String trackingNumber,
            String notes,
            List<OrderItemResponse> items,
            List<OrderStatusHistoryResponse> statusHistory,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {}

    public record RazorpayCreateOrderResponse(
            String orderNumber,
            String razorpayOrderId,
            long amountPaise,
            String currency,
            String keyId,
            String customerName,
            String customerEmail,
            String customerPhone,
            boolean simulatedMode,
            String fallbackReason
    ) {}

    public record RazorpayVerifyPaymentRequest(
            @NotBlank(message = "Order number is required")
            String orderNumber,

            @NotBlank(message = "Razorpay order ID is required")
            String razorpayOrderId,

            @NotBlank(message = "Razorpay payment ID is required")
            String razorpayPaymentId,

            @NotBlank(message = "Razorpay signature is required")
            String razorpaySignature
    ) {}

    public record CustomerSummaryResponse(
            Long id,
            String fullName,
            String email,
            String phone,
            String address,
            String city,
            String postalCode,
            boolean active,
            long orderCount,
            BigDecimal totalSpent,
            LocalDateTime createdAt
    ) {}

    public record AdminDashboardResponse(
            BigDecimal totalRevenue,
            long totalOrders,
            long totalCustomers,
            long totalProducts,
            long totalCategories,
            long lowStockCount,
            Map<String, Long> ordersByStatus,
            List<OrderResponse> recentOrders,
            List<CatalogDtos.ProductResponse> lowStockProducts
    ) {}
}
