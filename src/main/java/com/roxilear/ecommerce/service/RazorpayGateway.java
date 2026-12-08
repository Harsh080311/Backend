package com.roxilear.ecommerce.service;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.roxilear.ecommerce.exception.BadRequestException;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RazorpayGateway {

    private final String keyId;
    private final String keySecret;
    private final boolean allowTestFallback;

    public record GatewayOrderResult(String razorpayOrderId, boolean simulatedMode, String fallbackReason) {}

    public RazorpayGateway(
            @Value("${app.razorpay.key-id:}") String keyId,
            @Value("${app.razorpay.key-secret:}") String keySecret,
            @Value("${app.razorpay.allow-test-fallback:true}") boolean allowTestFallback) {
        this.keyId = keyId != null ? keyId.trim() : "";
        this.keySecret = keySecret != null ? keySecret.trim() : "";
        this.allowTestFallback = allowTestFallback;
    }

    public boolean isConfigured() {
        return !keyId.isEmpty() && !keySecret.isEmpty();
    }

    public boolean isAllowTestFallback() {
        return allowTestFallback;
    }

    public String getKeyId() {
        return keyId;
    }

    public String getKeySecret() {
        return keySecret;
    }

    public GatewayOrderResult createRazorpayOrder(long amountPaise, String currency, String receiptOrderNumber) {
        if (!isConfigured()) {
            if (allowTestFallback) {
                return new GatewayOrderResult(
                        "order_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                        true,
                        "Razorpay API keys not configured; using Test-Mode Simulator."
                );
            }
            throw new BadRequestException(
                    "Razorpay credentials are not configured on the server. Set RAZORPAY_KEY_ID and RAZORPAY_KEY_SECRET.");
        }
        try {
            RazorpayClient client = new RazorpayClient(keyId, keySecret);
            JSONObject options = new JSONObject();
            options.put("amount", amountPaise);
            options.put("currency", currency);
            options.put("receipt", receiptOrderNumber);
            options.put("payment_capture", 1);

            Order razorpayOrder = client.orders.create(options);
            return new GatewayOrderResult(razorpayOrder.get("id"), false, null);
        } catch (RazorpayException ex) {
            if (allowTestFallback) {
                return new GatewayOrderResult(
                        "order_sim_" + UUID.randomUUID().toString().replace("-", "").substring(0, 14),
                        true,
                        "Razorpay API rejected key (" + ex.getMessage() + "); switched to Test-Mode Simulator."
                );
            }
            throw new BadRequestException("Razorpay order creation failed: " + ex.getMessage());
        }
    }
}
