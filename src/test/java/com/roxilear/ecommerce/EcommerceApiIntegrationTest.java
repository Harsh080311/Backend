package com.roxilear.ecommerce;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.roxilear.ecommerce.service.RazorpayGateway;
import com.roxilear.ecommerce.service.RazorpayPaymentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import org.hamcrest.Matchers;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EcommerceApiIntegrationTest {

    private static final String TEST_RZP_KEY = "rzp_test_mock_key_id";
    private static final String TEST_RZP_SECRET = "mock_razorpay_secret_for_tests";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private RazorpayGateway razorpayGateway;

    @BeforeEach
    void setupRazorpayMock() {
        when(razorpayGateway.isConfigured()).thenReturn(true);
        when(razorpayGateway.isAllowTestFallback()).thenReturn(true);
        when(razorpayGateway.getKeyId()).thenReturn(TEST_RZP_KEY);
        when(razorpayGateway.getKeySecret()).thenReturn(TEST_RZP_SECRET);
        when(razorpayGateway.createRazorpayOrder(anyLong(), eq("INR"), anyString()))
                .thenAnswer(inv -> new RazorpayGateway.GatewayOrderResult(
                        "order_rzp_" + inv.getArgument(2, String.class),
                        false,
                        null
                ));
    }

    @Test
    void fullCustomerRazorpayAndAdminFlowWorksEndToEnd() throws Exception {
        // 1. Public browsing, search & filter
        mockMvc.perform(get("/api/categories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", Matchers.greaterThanOrEqualTo(6)));

        MvcResult productRes = mockMvc.perform(get("/api/products")
                        .param("q", "Headphones")
                        .param("inStock", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name", Matchers.containsString("Headphones")))
                .andReturn();

        JsonNode productJson = objectMapper.readTree(productRes.getResponse().getContentAsString());
        long productId = productJson.get("content").get(0).get("id").asLong();
        int initialStock = productJson.get("content").get(0).get("stockQuantity").asInt();

        // 2. Register new customer
        String registerPayload = """
                {
                  "fullName": "Jordan Vance",
                  "email": "jordan.vance@example.com",
                  "password": "Password123",
                  "phone": "9820199887",
                  "address": "42 MG Road",
                  "city": "Bengaluru",
                  "postalCode": "560001"
                }
                """;

        MvcResult regResult = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("ROLE_CUSTOMER"))
                .andReturn();

        String customerToken = objectMapper.readTree(regResult.getResponse().getContentAsString()).get("token").asText();

        // 3. Customer cannot access admin dashboard
        mockMvc.perform(get("/api/admin/dashboard")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());

        // 4. Add item to cart
        mockMvc.perform(post("/api/cart/items")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":" + productId + ",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));

        // 5. Initiate Razorpay checkout order (cart stays intact until verified)
        String checkoutPayload = """
                {
                  "shippingName": "Jordan Vance",
                  "shippingPhone": "9820199887",
                  "shippingAddress": "42 MG Road",
                  "shippingCity": "Bengaluru",
                  "shippingPostalCode": "560001",
                  "paymentMethod": "RAZORPAY"
                }
                """;

        MvcResult createRzpRes = mockMvc.perform(post("/api/payments/razorpay/create-order")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber", Matchers.startsWith("ORD-")))
                .andExpect(jsonPath("$.razorpayOrderId", Matchers.startsWith("order_rzp_")))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.keyId").value(TEST_RZP_KEY))
                .andExpect(jsonPath("$.amountPaise", Matchers.greaterThan(0)))
                .andReturn();

        JsonNode rzpJson = objectMapper.readTree(createRzpRes.getResponse().getContentAsString());
        String orderNumber = rzpJson.get("orderNumber").asText();
        String razorpayOrderId = rzpJson.get("razorpayOrderId").asText();
        String razorpayPaymentId = "pay_test_99887766";

        // Tampered signature must fail with 400
        mockMvc.perform(post("/api/payments/razorpay/verify")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "%s",
                                  "razorpayOrderId": "%s",
                                  "razorpayPaymentId": "%s",
                                  "razorpaySignature": "invalid_sig"
                                }
                                """.formatted(orderNumber, razorpayOrderId, razorpayPaymentId)))
                .andExpect(status().isBadRequest());

        // Valid HMAC-SHA256 signature completes order, marks PAID & CONFIRMED, and clears cart
        String validSignature = RazorpayPaymentService.computeHmacSha256Hex(
                razorpayOrderId + "|" + razorpayPaymentId,
                TEST_RZP_SECRET
        );

        MvcResult verifyRes = mockMvc.perform(post("/api/payments/razorpay/verify")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "orderNumber": "%s",
                                  "razorpayOrderId": "%s",
                                  "razorpayPaymentId": "%s",
                                  "razorpaySignature": "%s"
                                }
                                """.formatted(orderNumber, razorpayOrderId, razorpayPaymentId, validSignature)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.razorpayPaymentId").value(razorpayPaymentId))
                .andReturn();

        long orderId = objectMapper.readTree(verifyRes.getResponse().getContentAsString()).get("id").asLong();

        // Cart should now be empty & stock deducted by 2
        mockMvc.perform(get("/api/cart")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));

        mockMvc.perform(get("/api/products/" + productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQuantity").value(initialStock - 2));

        // 6. Track order as customer
        mockMvc.perform(get("/api/orders/" + orderNumber)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusHistory.length()").value(2));

        // 7. Admin login & manage order status
        MvcResult adminLogin = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@estore.com\",\"password\":\"Admin@123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value("ROLE_ADMIN"))
                .andReturn();

        String adminToken = objectMapper.readTree(adminLogin.getResponse().getContentAsString()).get("token").asText();

        mockMvc.perform(patch("/api/admin/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHIPPED\",\"trackingNumber\":\"TRK-TEST-777\",\"note\":\"Shipped via BlueDart\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"))
                .andExpect(jsonPath("$.trackingNumber").value("TRK-TEST-777"));

        // 8. Lightweight RAG AI Chatbot: guest product + policy retrieval & authenticated order tracking
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Recommend headphones under 20000\",\"sessionId\":\"test-rag-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", Matchers.containsString("Aether ANC Studio Headphones")))
                .andExpect(jsonPath("$.recommendedProducts[0].sku").value("AUD-101"))
                .andExpect(jsonPath("$.sources.length()", Matchers.greaterThan(0)));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What is the status of my order " + orderNumber + "?\",\"sessionId\":\"test-rag-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", Matchers.containsString(orderNumber)));
    }
}
