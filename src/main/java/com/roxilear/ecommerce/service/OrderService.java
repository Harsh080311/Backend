package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.CatalogDtos.PagedResponse;
import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.entity.*;
import com.roxilear.ecommerce.exception.BadRequestException;
import com.roxilear.ecommerce.exception.ResourceNotFoundException;
import com.roxilear.ecommerce.repository.CartItemRepository;
import com.roxilear.ecommerce.repository.OrderRepository;
import com.roxilear.ecommerce.repository.ProductRepository;
import com.roxilear.ecommerce.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;

    public OrderService(
            OrderRepository orderRepository,
            CartItemRepository cartItemRepository,
            ProductRepository productRepository,
            UserRepository userRepository) {
        this.orderRepository = orderRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public OrderResponse placeOrder(Long userId, PlaceOrderRequest request) {
        Order saved = createPendingOrderFromCart(userId, request, true);
        return toOrderResponse(saved);
    }

    @Transactional
    public Order createPendingOrderFromCart(Long userId, PlaceOrderRequest request, boolean clearCartImmediately) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        List<CartItem> cartItems = cartItemRepository.findByUserIdOrderByCreatedAtAsc(userId);
        if (cartItems.isEmpty()) {
            throw new BadRequestException("Your shopping cart is empty");
        }

        String paymentMethod = request.paymentMethod().trim().toUpperCase();

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setUser(user);
        order.setStatus(OrderStatus.PENDING);
        order.setShippingName(request.shippingName().trim());
        order.setShippingPhone(request.shippingPhone().trim());
        order.setShippingAddress(request.shippingAddress().trim());
        order.setShippingCity(request.shippingCity().trim());
        order.setShippingPostalCode(request.shippingPostalCode().trim());
        order.setPaymentMethod(paymentMethod);
        order.setPaymentStatus("COD".equals(paymentMethod) ? "PENDING_COD" : "AWAITING_PAYMENT");
        order.setNotes(request.notes());

        BigDecimal subtotal = BigDecimal.ZERO;

        for (CartItem cartItem : cartItems) {
            Product product = productRepository.findById(cartItem.getProduct().getId())
                    .orElseThrow(() -> new ResourceNotFoundException("Product no longer exists"));

            if (!product.isActive()) {
                throw new BadRequestException(product.getName() + " is no longer available for purchase");
            }
            if (product.getStockQuantity() < cartItem.getQuantity()) {
                throw new BadRequestException("Insufficient stock for " + product.getName()
                        + " (requested " + cartItem.getQuantity() + ", available " + product.getStockQuantity() + ")");
            }

            product.setStockQuantity(product.getStockQuantity() - cartItem.getQuantity());
            productRepository.save(product);

            BigDecimal lineTotal = product.getPrice()
                    .multiply(BigDecimal.valueOf(cartItem.getQuantity()))
                    .setScale(2, RoundingMode.HALF_UP);

            OrderItem orderItem = new OrderItem();
            orderItem.setProduct(product);
            orderItem.setProductName(product.getName());
            orderItem.setProductSku(product.getSku());
            orderItem.setProductImageUrl(product.getImageUrl());
            orderItem.setUnitPrice(product.getPrice());
            orderItem.setQuantity(cartItem.getQuantity());
            orderItem.setLineTotal(lineTotal);
            order.addItem(orderItem);

            subtotal = subtotal.add(lineTotal);
        }

        subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
        BigDecimal shippingFee = subtotal.compareTo(CartService.FREE_SHIPPING_THRESHOLD) >= 0
                ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                : CartService.STANDARD_SHIPPING_FEE;
        BigDecimal taxAmount = subtotal.multiply(CartService.TAX_RATE).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalAmount = subtotal.add(shippingFee).add(taxAmount).setScale(2, RoundingMode.HALF_UP);

        order.setSubtotal(subtotal);
        order.setShippingFee(shippingFee);
        order.setTaxAmount(taxAmount);
        order.setTotalAmount(totalAmount);
        order.addStatusHistory(OrderStatus.PENDING, "RAZORPAY".equals(paymentMethod)
                ? "Order initiated — awaiting Razorpay payment"
                : "Order placed by customer");

        Order saved = orderRepository.save(order);
        if (clearCartImmediately) {
            cartItemRepository.deleteByUserId(userId);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public PagedResponse<OrderResponse> getCustomerOrders(Long userId, int page, int size) {
        Page<Order> result = orderRepository.findByUserIdOrderByCreatedAtDesc(
                userId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50))
        );
        return new PagedResponse<>(
                result.getContent().stream().map(this::toOrderResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast()
        );
    }

    @Transactional(readOnly = true)
    public OrderResponse getCustomerOrderByNumber(Long userId, String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));
        if (!order.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Order not found: " + orderNumber);
        }
        return toOrderResponse(order);
    }

    @Transactional
    public OrderResponse cancelCustomerOrder(Long userId, String orderNumber) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));
        if (!order.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Order not found: " + orderNumber);
        }
        if (order.getStatus() == OrderStatus.CANCELLED) {
            throw new BadRequestException("Order is already cancelled");
        }
        if (order.getStatus() != OrderStatus.PENDING && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BadRequestException("Orders that are already " + order.getStatus() + " cannot be cancelled");
        }

        restoreStock(order);
        order.setStatus(OrderStatus.CANCELLED);
        order.addStatusHistory(OrderStatus.CANCELLED, "Cancelled by customer");
        return toOrderResponse(orderRepository.save(order));
    }

    public void restoreStock(Order order) {
        for (OrderItem item : order.getItems()) {
            if (item.getProduct() != null) {
                Product product = item.getProduct();
                product.setStockQuantity(product.getStockQuantity() + item.getQuantity());
                productRepository.save(product);
            }
        }
    }

    public OrderResponse toOrderResponse(Order o) {
        List<OrderItemResponse> itemResponses = o.getItems().stream()
                .map(i -> new OrderItemResponse(
                        i.getId(),
                        i.getProduct() != null ? i.getProduct().getId() : null,
                        i.getProductName(),
                        i.getProductSku(),
                        i.getProductImageUrl(),
                        i.getUnitPrice(),
                        i.getQuantity(),
                        i.getLineTotal()
                ))
                .toList();

        List<OrderStatusHistoryResponse> historyResponses = o.getStatusHistory().stream()
                .map(h -> new OrderStatusHistoryResponse(h.getStatus(), h.getNote(), h.getChangedAt()))
                .toList();

        return new OrderResponse(
                o.getId(),
                o.getOrderNumber(),
                o.getUser().getId(),
                o.getUser().getFullName(),
                o.getUser().getEmail(),
                o.getStatus(),
                o.getSubtotal(),
                o.getShippingFee(),
                o.getTaxAmount(),
                o.getTotalAmount(),
                o.getShippingName(),
                o.getShippingPhone(),
                o.getShippingAddress(),
                o.getShippingCity(),
                o.getShippingPostalCode(),
                o.getPaymentMethod(),
                o.getPaymentStatus(),
                o.getRazorpayOrderId(),
                o.getRazorpayPaymentId(),
                o.getTrackingNumber(),
                o.getNotes(),
                itemResponses,
                historyResponses,
                o.getCreatedAt(),
                o.getUpdatedAt()
        );
    }

    private String generateOrderNumber() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "ORD-" + datePart + "-" + randomPart;
    }
}
