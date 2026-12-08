package com.roxilear.ecommerce.controller;

import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.security.AppUserDetails;
import com.roxilear.ecommerce.service.RazorpayPaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/payments/razorpay")
public class PaymentController {

    private final RazorpayPaymentService razorpayPaymentService;

    public PaymentController(RazorpayPaymentService razorpayPaymentService) {
        this.razorpayPaymentService = razorpayPaymentService;
    }

    @PostMapping("/create-order")
    public ResponseEntity<RazorpayCreateOrderResponse> createOrder(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody PlaceOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(razorpayPaymentService.initiateCheckoutOrder(principal.getId(), request));
    }

    @PostMapping("/verify")
    public ResponseEntity<OrderResponse> verifyPayment(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody RazorpayVerifyPaymentRequest request) {
        return ResponseEntity.ok(razorpayPaymentService.verifyAndCompletePayment(principal.getId(), request));
    }

    @PostMapping("/simulate-complete/{orderNumber}")
    public ResponseEntity<OrderResponse> simulateComplete(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable String orderNumber,
            @RequestBody(required = false) Map<String, String> body) {
        String method = body != null ? body.get("method") : null;
        return ResponseEntity.ok(razorpayPaymentService.completeSimulatedPayment(principal.getId(), orderNumber, method));
    }

    @PostMapping("/cancel/{orderNumber}")
    public ResponseEntity<Map<String, String>> cancelUnpaid(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable String orderNumber,
            @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        razorpayPaymentService.cancelUnpaidOrder(principal.getId(), orderNumber, reason);
        return ResponseEntity.ok(Map.of("message", "Pending payment cancelled and stock released"));
    }
}
