package com.roxilear.ecommerce.controller;

import com.roxilear.ecommerce.dto.CatalogDtos.PagedResponse;
import com.roxilear.ecommerce.dto.OrderDtos.*;
import com.roxilear.ecommerce.entity.OrderStatus;
import com.roxilear.ecommerce.service.AdminService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/dashboard")
    public ResponseEntity<AdminDashboardResponse> getDashboard() {
        return ResponseEntity.ok(adminService.getDashboardSummary());
    }

    @GetMapping("/customers")
    public ResponseEntity<PagedResponse<CustomerSummaryResponse>> listCustomers(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.getCustomers(q, page, size));
    }

    @PatchMapping("/customers/{id}/status")
    public ResponseEntity<CustomerSummaryResponse> toggleCustomerStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Boolean> body) {
        Boolean active = body.get("active");
        if (active == null) {
            throw new com.roxilear.ecommerce.exception.BadRequestException("'active' boolean field is required");
        }
        return ResponseEntity.ok(adminService.updateCustomerActiveStatus(id, active));
    }

    @GetMapping("/orders")
    public ResponseEntity<PagedResponse<OrderResponse>> listOrders(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(adminService.getAllOrders(q, status, page, size));
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.getOrderById(id));
    }

    @PatchMapping("/orders/{id}/status")
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable Long id,
            @Valid @RequestBody UpdateOrderStatusRequest request) {
        return ResponseEntity.ok(adminService.updateOrderStatus(id, request));
    }
}
