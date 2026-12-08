package com.roxilear.ecommerce.rag;

import com.roxilear.ecommerce.entity.ChatMessage;
import com.roxilear.ecommerce.entity.Product;
import com.roxilear.ecommerce.rag.LightweightRagRetriever.ScoredDocument;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class LightweightLlmClient {

    private final String provider;
    private final String baseUrl;
    private final String model;
    private final String apiKey;
    private final RestClient restClient;

    public record GenerationResult(String reply, String engineUsed) {}

    public LightweightLlmClient(
            @Value("${app.ai.provider:auto}") String provider,
            @Value("${app.ai.base-url:http://localhost:11434}") String baseUrl,
            @Value("${app.ai.model:qwen2.5:0.5b}") String model,
            @Value("${app.ai.api-key:}") String apiKey) {
        this.provider = provider != null ? provider.trim().toLowerCase(Locale.ROOT) : "auto";
        this.baseUrl = baseUrl != null ? baseUrl.trim().replaceAll("/+$", "") : "http://localhost:11434";
        this.model = model != null ? model.trim() : "qwen2.5:0.5b";
        this.apiKey = apiKey != null ? apiKey.trim() : "";

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(1500);
        factory.setReadTimeout(8000);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public GenerationResult generate(
            String userMessage,
            List<ScoredDocument> retrievedDocs,
            List<ChatMessage> history,
            BigDecimal maxBudget) {

        String contextBlock = buildContextBlock(retrievedDocs);
        String systemPrompt = """
                You are E Store AI, a concise, helpful e-commerce shopping assistant.
                Answer ONLY using the provided STORE CONTEXT below. Do not invent prices, stock counts, or order statuses.
                Prices are in Indian Rupees (₹). Keep answers clear, friendly, and under 120 words.

                STORE CONTEXT:
                %s
                """.formatted(contextBlock);

        // 1. Try OpenAI-compatible endpoint if explicitly configured with an API key
        if (("openai".equals(provider) || ("auto".equals(provider) && !apiKey.isEmpty())) && !apiKey.isEmpty()) {
            try {
                String llmReply = callOpenAiCompatible(systemPrompt, history, userMessage);
                if (llmReply != null && !llmReply.isBlank()) {
                    return new GenerationResult(llmReply.trim(), "rag+" + model);
                }
            } catch (Exception ignored) {
                // Fall back safely to lightweight local RAG synthesizer
            }
        }

        // 2. Try lightweight local Ollama model (e.g., qwen2.5:0.5b / llama3.2:1b) if running
        if ("ollama".equals(provider) || "auto".equals(provider)) {
            try {
                String ollamaReply = callOllama(systemPrompt, history, userMessage);
                if (ollamaReply != null && !ollamaReply.isBlank()) {
                    return new GenerationResult(ollamaReply.trim(), "ollama/" + model);
                }
            } catch (Exception ignored) {
                // Ollama not running locally; fall back cleanly to pure-Java grounded RAG
            }
        }

        // 3. Built-in ultra-fast pure-Java grounded RAG synthesizer (zero external dependencies)
        return new GenerationResult(synthesizeGroundedReply(userMessage, retrievedDocs, maxBudget), "lightweight-tfidf-rag");
    }

    @SuppressWarnings("unchecked")
    private String callOllama(String systemPrompt, List<ChatMessage> history, String userMessage) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        history.stream().skip(Math.max(0, history.size() - 4)).forEach(h ->
                messages.add(Map.of("role", "USER".equalsIgnoreCase(h.getRole()) ? "user" : "assistant", "content", h.getContent()))
        );
        messages.add(Map.of("role", "user", "content", userMessage));

        Map<String, Object> body = Map.of(
                "model", model,
                "messages", messages,
                "stream", false
        );

        Map<String, Object> resp = restClient.post()
                .uri(baseUrl + "/api/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (resp != null && resp.get("message") instanceof Map<?, ?> msgMap) {
            Object content = msgMap.get("content");
            return content != null ? content.toString() : null;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private String callOpenAiCompatible(String systemPrompt, List<ChatMessage> history, String userMessage) {
        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", systemPrompt));
        history.stream().skip(Math.max(0, history.size() - 4)).forEach(h ->
                messages.add(Map.of("role", "USER".equalsIgnoreCase(h.getRole()) ? "user" : "assistant", "content", h.getContent()))
        );
        messages.add(Map.of("role", "user", "content", userMessage));

        Map<String, Object> body = Map.of(
                "model", model,
                "messages", messages,
                "temperature", 0.3
        );

        String endpoint = baseUrl.contains("/v1") ? baseUrl + "/chat/completions" : "https://api.openai.com/v1/chat/completions";
        Map<String, Object> resp = restClient.post()
                .uri(endpoint)
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (resp != null && resp.get("choices") instanceof List<?> choices && !choices.isEmpty()) {
            Object first = choices.get(0);
            if (first instanceof Map<?, ?> choiceMap && choiceMap.get("message") instanceof Map<?, ?> msgMap) {
                Object content = msgMap.get("content");
                return content != null ? content.toString() : null;
            }
        }
        return null;
    }

    private String synthesizeGroundedReply(String userMessage, List<ScoredDocument> docs, BigDecimal maxBudget) {
        String q = userMessage.toLowerCase(Locale.ROOT);
        if (docs.isEmpty()) {
            return "I couldn't find an exact match in our catalog yet. Try asking about headphones, smartwatches, keyboards, cameras, shipping, or Razorpay payments!";
        }

        List<ScoredDocument> orderDocs = docs.stream()
                .filter(d -> "ORDER".equals(d.document().type()))
                .toList();
        List<ScoredDocument> policyDocs = docs.stream()
                .filter(d -> "POLICY".equals(d.document().type()))
                .toList();
        List<ScoredDocument> productDocs = docs.stream()
                .filter(d -> "PRODUCT".equals(d.document().type()) && d.document().product() != null)
                .toList();

        NumberFormat inrFormat = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

        // Handle customer order tracking queries
        if (!orderDocs.isEmpty() && (q.contains("order") || q.contains("track") || q.contains("status") || q.contains("ord-"))) {
            StringBuilder sb = new StringBuilder("Here is what I found for your order(s):\n");
            for (ScoredDocument sd : orderDocs.stream().limit(2).toList()) {
                sb.append("• ").append(sd.document().content()).append("\n");
            }
            return sb.toString().trim();
        }

        if ((q.contains("order") || q.contains("track")) && orderDocs.isEmpty() && q.contains("my")) {
            return "Please sign in to your customer account to view live status for your orders, or open My Orders using your ORD- order number.";
        }

        // Handle store policy / shipping / Razorpay questions
        if (!policyDocs.isEmpty() && (q.contains("ship") || q.contains("gst") || q.contains("tax") || q.contains("razorpay")
                || q.contains("pay") || q.contains("upi") || q.contains("return") || q.contains("cancel") || q.contains("warranty"))) {
            StringBuilder sb = new StringBuilder();
            for (ScoredDocument sd : policyDocs.stream().limit(2).toList()) {
                sb.append("**").append(sd.document().title()).append(":** ").append(sd.document().content()).append("\n\n");
            }
            return sb.toString().trim();
        }

        // Handle product recommendations & catalog Q&A
        if (!productDocs.isEmpty()) {
            List<Product> filtered = productDocs.stream()
                    .map(sd -> sd.document().product())
                    .filter(p -> maxBudget == null || p.getPrice().compareTo(maxBudget) <= 0)
                    .limit(3)
                    .toList();

            if (filtered.isEmpty() && maxBudget != null) {
                Product cheapest = productDocs.get(0).document().product();
                return String.format(
                        "I didn't find matching items under %s, though the closest match is **%s** at %s (%s). You can click any product card below or filter by price on the Shop page.",
                        inrFormat.format(maxBudget),
                        cheapest.getName(),
                        inrFormat.format(cheapest.getPrice()),
                        cheapest.getStockQuantity() > 0 ? cheapest.getStockQuantity() + " in stock" : "Out of stock"
                );
            }

            StringBuilder sb = new StringBuilder();
            sb.append(maxBudget != null
                    ? "Here are the top in-catalog matches within your budget:\n"
                    : "Here are the best matches from our catalog:\n");

            for (Product p : filtered) {
                String stock = p.getStockQuantity() > 0 ? p.getStockQuantity() + " in stock" : "Out of stock";
                sb.append(String.format("• **%s** (%s) — %s · %s\n",
                        p.getName(), p.getCategory().getName(), inrFormat.format(p.getPrice()), stock));
            }
            sb.append("\nClick any card below to inspect specs or add directly to your cart.");
            return sb.toString().trim();
        }

        // Fallback to top retrieved document snippet
        ScoredDocument top = docs.get(0);
        return "**" + top.document().title() + ":** " + top.document().content();
    }

    private String buildContextBlock(List<ScoredDocument> docs) {
        return docs.stream()
                .map(sd -> String.format("[%s | score=%.2f] %s: %s",
                        sd.document().type(), sd.score(), sd.document().title(), sd.document().content()))
                .collect(Collectors.joining("\n"));
    }
}
