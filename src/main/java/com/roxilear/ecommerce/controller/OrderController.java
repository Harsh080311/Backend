package com.roxilear.ecommerce.controller;

import com.roxilear.ecommerce.dto.CatalogDtos.PagedResponse;
import com.roxilear.ecommerce.dto.OrderDtos.OrderResponse;
import com.roxilear.ecommerce.dto.OrderDtos.PlaceOrderRequest;
import com.roxilear.ecommerce.security.AppUserDetails;
import com.roxilear.ecommerce.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody PlaceOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(orderService.placeOrder(principal.getId(), request));
    }

    @GetMapping
    public ResponseEntity<PagedResponse<OrderResponse>> myOrders(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(orderService.getCustomerOrders(principal.getId(), page, size));
    }

    @GetMapping("/{orderNumber}")
    public ResponseEntity<OrderResponse> trackOrder(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.getCustomerOrderByNumber(principal.getId(), orderNumber));
    }

    @PatchMapping("/{orderNumber}/cancel")
    public ResponseEntity<OrderResponse> cancelOrder(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable String orderNumber) {
        return ResponseEntity.ok(orderService.cancelCustomerOrder(principal.getId(), orderNumber));
    }
}
