package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.entity.Order;
import com.roxilear.ecommerce.entity.OrderStatus;
import com.roxilear.ecommerce.exception.BadRequestException;
import com.roxilear.ecommerce.exception.ResourceNotFoundException;
import com.roxilear.ecommerce.repository.CartItemRepository;
import com.roxilear.ecommerce.repository.OrderRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

@Service
public class RazorpayPaymentService {

    private final RazorpayGateway razorpayGateway;
    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final CartItemRepository cartItemRepository;
    private final String currency;

    public RazorpayPaymentService(
            RazorpayGateway razorpayGateway,
            OrderService orderService,
            OrderRepository orderRepository,
            CartItemRepository cartItemRepository,
            @Value("${app.razorpay.currency:INR}") String currency) {
        this.razorpayGateway = razorpayGateway;
        this.orderService = orderService;
        this.orderRepository = orderRepository;
        this.cartItemRepository = cartItemRepository;
        this.currency = currency;
    }

    @Transactional
    public RazorpayCreateOrderResponse initiateCheckoutOrder(Long userId, PlaceOrderRequest request) {
        PlaceOrderRequest normalized = new PlaceOrderRequest(
                request.shippingName(),
                request.shippingPhone(),
                request.shippingAddress(),
                request.shippingCity(),
                request.shippingPostalCode(),
                "RAZORPAY",
                request.notes()
        );

        Order order = orderService.createPendingOrderFromCart(userId, normalized, false);
        long amountPaise = order.getTotalAmount()
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();

        RazorpayGateway.GatewayOrderResult gatewayOrder =
                razorpayGateway.createRazorpayOrder(amountPaise, currency, order.getOrderNumber());

        order.setRazorpayOrderId(gatewayOrder.razorpayOrderId());
        orderRepository.save(order);

        return new RazorpayCreateOrderResponse(
                order.getOrderNumber(),
                gatewayOrder.razorpayOrderId(),
                amountPaise,
                currency,
                razorpayGateway.getKeyId(),
                order.getShippingName(),
                order.getUser().getEmail(),
                order.getShippingPhone(),
                gatewayOrder.simulatedMode(),
                gatewayOrder.fallbackReason()
        );
    }

    @Transactional
    public OrderResponse verifyAndCompletePayment(Long userId, RazorpayVerifyPaymentRequest request) {
        Order order = orderRepository.findByOrderNumber(request.orderNumber())
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + request.orderNumber()));

        if (!order.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Order not found: " + request.orderNumber());
        }

        if (!request.razorpayOrderId().equals(order.getRazorpayOrderId())) {
            throw new BadRequestException("Razorpay order ID mismatch");
        }

        if ("PAID".equals(order.getPaymentStatus())) {
            return orderService.toOrderResponse(order);
        }

        String expectedSignature = computeHmacSha256Hex(
                request.razorpayOrderId() + "|" + request.razorpayPaymentId(),
                razorpayGateway.getKeySecret()
        );

        boolean valid = MessageDigest.isEqual(
                expectedSignature.getBytes(StandardCharsets.UTF_8),
                request.razorpaySignature().trim().getBytes(StandardCharsets.UTF_8)
        );
        if (!valid) {
            throw new BadRequestException("Invalid Razorpay payment signature");
        }

        return finalizePaidOrder(userId, order, request.razorpayPaymentId().trim(), request.razorpaySignature().trim(),
                "Razorpay payment verified (" + request.razorpayPaymentId() + ")");
    }

    @Transactional
    public OrderResponse completeSimulatedPayment(Long userId, String orderNumber, String methodLabel) {
        if (!razorpayGateway.isAllowTestFallback()) {
            throw new BadRequestException("Simulated payments are disabled");
        }

        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));

        if (!order.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Order not found: " + orderNumber);
        }

        if (order.getRazorpayOrderId() == null || !order.getRazorpayOrderId().startsWith("order_sim_")) {
            throw new BadRequestException("Only test-fallback orders can use simulated completion");
        }

        if ("PAID".equals(order.getPaymentStatus())) {
            return orderService.toOrderResponse(order);
        }

        String simPaymentId = "pay_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14);
        String secret = razorpayGateway.getKeySecret().isEmpty() ? "local_test_secret" : razorpayGateway.getKeySecret();
        String sig = computeHmacSha256Hex(order.getRazorpayOrderId() + "|" + simPaymentId, secret);
        String label = (methodLabel != null && !methodLabel.isBlank()) ? methodLabel.trim() : "Razorpay Test Simulator";

        return finalizePaidOrder(userId, order, simPaymentId, sig,
                "Paid via " + label + " (" + simPaymentId + ")");
    }

    private OrderResponse finalizePaidOrder(Long userId, Order order, String paymentId, String signature, String historyNote) {
        order.setRazorpayPaymentId(paymentId);
        order.setRazorpaySignature(signature);
        order.setPaymentStatus("PAID");
        order.setStatus(OrderStatus.CONFIRMED);
        order.addStatusHistory(OrderStatus.CONFIRMED, historyNote);

        Order saved = orderRepository.save(order);
        cartItemRepository.deleteByUserId(userId);
        return orderService.toOrderResponse(saved);
    }

    @Transactional
    public void cancelUnpaidOrder(Long userId, String orderNumber, String reason) {
        Order order = orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found: " + orderNumber));

        if (!order.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("Order not found: " + orderNumber);
        }

        if ("PAID".equals(order.getPaymentStatus()) || order.getStatus() == OrderStatus.CANCELLED) {
            return;
        }

        orderService.restoreStock(order);
        order.setPaymentStatus("FAILED");
        order.setStatus(OrderStatus.CANCELLED);
        order.addStatusHistory(OrderStatus.CANCELLED,
                reason != null && !reason.isBlank() ? reason : "Payment cancelled by customer");
        orderRepository.save(order);
    }

    public static String computeHmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            mac.init(secretKey);
            byte[] hash = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute Razorpay HMAC-SHA256 signature", ex);
        }
    }
}
