package com.roxilear.ecommerce.rag;

import com.roxilear.ecommerce.entity.Category;
import com.roxilear.ecommerce.entity.Order;
import com.roxilear.ecommerce.entity.OrderItem;
import com.roxilear.ecommerce.entity.Product;
import com.roxilear.ecommerce.repository.CategoryRepository;
import com.roxilear.ecommerce.repository.OrderRepository;
import com.roxilear.ecommerce.repository.ProductRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class LightweightRagRetriever {

    private static final Set<String> STOP_WORDS = Set.of(
            "a", "an", "the", "is", "are", "was", "were", "be", "been", "to", "of", "and",
            "or", "in", "on", "for", "with", "at", "by", "from", "do", "does", "did",
            "can", "could", "would", "should", "what", "which", "who", "how", "when",
            "where", "me", "my", "you", "your", "i", "we", "it", "this", "that", "there",
            "any", "some", "have", "has", "about", "tell", "show", "find", "give", "please"
    );

    private static final Pattern BUDGET_PATTERN = Pattern.compile(
            "(?:under|below|less than|max|budget|upto|up to)\\s*(?:₹|rs\\.?|inr)?\\s*([0-9][0-9,]*)",
            Pattern.CASE_INSENSITIVE
    );

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final OrderRepository orderRepository;

    public LightweightRagRetriever(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            OrderRepository orderRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.orderRepository = orderRepository;
    }

    public record ScoredDocument(RagDocument document, double score) {}

    public BigDecimal extractMaxBudget(String query) {
        if (query == null) return null;
        Matcher m = BUDGET_PATTERN.matcher(query);
        if (m.find()) {
            try {
                return new BigDecimal(m.group(1).replace(",", ""));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public List<ScoredDocument> retrieve(String query, Long authenticatedUserId, int topK) {
        List<RagDocument> corpus = buildCorpus(authenticatedUserId);
        if (corpus.isEmpty()) {
            return List.of();
        }

        List<String> queryTokens = tokenize(query);
        BigDecimal maxBudget = extractMaxBudget(query);
        String normalizedQuery = query.toLowerCase(Locale.ROOT);

        // Compute document frequencies across corpus for TF-IDF weighting
        List<List<String>> docTokensList = new ArrayList<>(corpus.size());
        Map<String, Integer> docFreq = new HashMap<>();

        for (RagDocument doc : corpus) {
            List<String> tokens = tokenize(doc.title() + " " + doc.content());
            docTokensList.add(tokens);
            for (String uniqueToken : new HashSet<>(tokens)) {
                docFreq.merge(uniqueToken, 1, Integer::sum);
            }
        }

        int numDocs = corpus.size();
        Map<String, Double> queryVec = buildTfIdfVector(queryTokens, docFreq, numDocs);

        List<ScoredDocument> scored = new ArrayList<>(corpus.size());
        for (int i = 0; i < corpus.size(); i++) {
            RagDocument doc = corpus.get(i);
            Map<String, Double> docVec = buildTfIdfVector(docTokensList.get(i), docFreq, numDocs);
            double cosine = cosineSimilarity(queryVec, docVec);

            // Lightweight lexical + domain boosts
            double boost = 0.0;
            String titleLower = doc.title().toLowerCase(Locale.ROOT);
            for (String qt : queryTokens) {
                if (titleLower.contains(qt)) {
                    boost += 0.14;
                }
            }

            if ("ORDER".equals(doc.type()) && (normalizedQuery.contains("order") || normalizedQuery.contains("track") || normalizedQuery.contains("ord-"))) {
                boost += 0.25;
            }

            if (doc.product() != null) {
                Product p = doc.product();
                if (normalizedQuery.contains(p.getSku().toLowerCase(Locale.ROOT))) {
                    boost += 0.6;
                }
                if (maxBudget != null) {
                    if (p.getPrice().compareTo(maxBudget) <= 0) {
                        boost += 0.18;
                    } else {
                        boost -= 0.25;
                    }
                }
            }

            double finalScore = Math.max(0.0, Math.min(1.0, cosine + boost));
            if (finalScore > 0.04) {
                scored.add(new ScoredDocument(doc, finalScore));
            }
        }

        scored.sort((a, b) -> Double.compare(b.score(), a.score()));

        // Fallback if query is generic (e.g. "hi", "recommend something")
        if (scored.isEmpty()) {
            return corpus.stream()
                    .filter(d -> "PRODUCT".equals(d.type()) && d.product() != null && d.product().isFeatured())
                    .limit(topK)
                    .map(d -> new ScoredDocument(d, 0.5))
                    .toList();
        }

        return scored.stream().limit(topK).toList();
    }

    private List<RagDocument> buildCorpus(Long authenticatedUserId) {
        List<RagDocument> docs = new ArrayList<>();

        for (Product p : productRepository.findAll()) {
            if (!p.isActive()) continue;
            String stockText = p.getStockQuantity() > 0
                    ? p.getStockQuantity() + " units in stock"
                    : "currently out of stock";
            String content = String.format(
                    "Product %s (SKU %s) by %s in category %s. Price: INR %.2f. Availability: %s. %s",
                    p.getName(),
                    p.getSku(),
                    p.getBrand() != null ? p.getBrand() : "E Store",
                    p.getCategory().getName(),
                    p.getPrice(),
                    stockText,
                    p.getDescription() != null ? p.getDescription() : ""
            );
            docs.add(new RagDocument("product-" + p.getId(), "PRODUCT", p.getName(), content, p));
        }

        for (Category c : categoryRepository.findAllByActiveTrueOrderByNameAsc()) {
            String content = "Category " + c.getName() + " (" + c.getSlug() + "): "
                    + (c.getDescription() != null ? c.getDescription() : "Curated products in " + c.getName());
            docs.add(new RagDocument("category-" + c.getId(), "CATEGORY", c.getName(), content, null));
        }

        docs.addAll(policyDocuments());

        if (authenticatedUserId != null) {
            List<Order> userOrders = orderRepository
                    .findByUserIdOrderByCreatedAtDesc(authenticatedUserId, PageRequest.of(0, 5))
                    .getContent();
            for (Order o : userOrders) {
                String itemsSummary = o.getItems().stream()
                        .map(OrderItem::getProductName)
                        .collect(Collectors.joining(", "));
                String tracking = o.getTrackingNumber() != null ? " Tracking number: " + o.getTrackingNumber() + "." : "";
                String content = String.format(
                        "Customer order %s has status %s, payment status %s (%s), total INR %.2f. Items: %s.%s",
                        o.getOrderNumber(),
                        o.getStatus(),
                        o.getPaymentStatus(),
                        o.getPaymentMethod(),
                        o.getTotalAmount(),
                        itemsSummary,
                        tracking
                );
                docs.add(new RagDocument("order-" + o.getOrderNumber(), "ORDER", "Order " + o.getOrderNumber(), content, null));
            }
        }

        return docs;
    }

    private List<RagDocument> policyDocuments() {
        return List.of(
                new RagDocument(
                        "policy-shipping",
                        "POLICY",
                        "Shipping & Tax Policy",
                        "Orders of INR 2,500 or above qualify for FREE standard shipping across India. "
                                + "Orders under INR 2,500 have a flat INR 99 shipping fee. "
                                + "Applicable GST of 18% is calculated transparently at cart and checkout.",
                        null
                ),
                new RagDocument(
                        "policy-razorpay",
                        "POLICY",
                        "Razorpay Payments & Security",
                        "E Store uses Razorpay Secure Checkout supporting UPI, Credit & Debit Cards, NetBanking, and Wallets in INR. "
                                + "Every transaction is verified server-side with HMAC-SHA256 signatures before order confirmation.",
                        null
                ),
                new RagDocument(
                        "policy-orders-returns",
                        "POLICY",
                        "Order Tracking, Cancellations & Returns",
                        "Customers can track orders in real time on the My Orders page using their ORD- order number across stages: "
                                + "PENDING, CONFIRMED, PROCESSING, SHIPPED, and DELIVERED. "
                                + "Orders in PENDING or CONFIRMED status can be cancelled directly by the customer with automatic stock restoration. "
                                + "All products include a 30-day return window and 1-year manufacturer warranty.",
                        null
                )
        );
    }

    private Map<String, Double> buildTfIdfVector(List<String> tokens, Map<String, Integer> docFreq, int numDocs) {
        if (tokens.isEmpty()) return Map.of();
        Map<String, Integer> tf = new HashMap<>();
        for (String t : tokens) {
            tf.merge(t, 1, Integer::sum);
        }
        Map<String, Double> vec = new HashMap<>();
        for (Map.Entry<String, Integer> entry : tf.entrySet()) {
            String term = entry.getKey();
            double tfWeight = 1.0 + Math.log(entry.getValue());
            int df = docFreq.getOrDefault(term, 0);
            double idf = Math.log((numDocs + 1.0) / (df + 1.0)) + 1.0;
            vec.put(term, tfWeight * idf);
        }
        return vec;
    }

    private double cosineSimilarity(Map<String, Double> a, Map<String, Double> b) {
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (double v : a.values()) normA += v * v;
        for (double v : b.values()) normB += v * v;
        for (Map.Entry<String, Double> entry : a.entrySet()) {
            Double bv = b.get(entry.getKey());
            if (bv != null) {
                dot += entry.getValue() * bv;
            }
        }
        if (normA == 0.0 || normB == 0.0) return 0.0;
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) return List.of();
        String cleaned = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s]", " ");
        String[] parts = cleaned.trim().split("\\s+");
        List<String> tokens = new ArrayList<>();
        for (String p : parts) {
            if (p.length() >= 2 && !STOP_WORDS.contains(p)) {
                tokens.add(p);
            }
        }
        return tokens;
    }
}
