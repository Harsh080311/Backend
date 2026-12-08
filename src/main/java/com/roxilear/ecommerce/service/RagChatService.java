package com.roxilear.ecommerce.service;

import com.roxilear.ecommerce.dto.CatalogDtos.ProductResponse;
import com.roxilear.ecommerce.dto.ChatDtos.*;
import com.roxilear.ecommerce.entity.ChatMessage;
import com.roxilear.ecommerce.rag.LightweightLlmClient;
import com.roxilear.ecommerce.rag.LightweightRagRetriever;
import com.roxilear.ecommerce.rag.LightweightRagRetriever.ScoredDocument;
import com.roxilear.ecommerce.repository.ChatMessageRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RagChatService {

    private final LightweightRagRetriever retriever;
    private final LightweightLlmClient llmClient;
    private final ChatMessageRepository chatMessageRepository;
    private final ProductService productService;

    public RagChatService(
            LightweightRagRetriever retriever,
            LightweightLlmClient llmClient,
            ChatMessageRepository chatMessageRepository,
            ProductService productService) {
        this.retriever = retriever;
        this.llmClient = llmClient;
        this.chatMessageRepository = chatMessageRepository;
        this.productService = productService;
    }

    @Transactional
    public ChatResponse chat(ChatRequest request, Long authenticatedUserId) {
        String sessionId = (request.sessionId() != null && !request.sessionId().isBlank())
                ? request.sessionId().trim()
                : "chat-" + UUID.randomUUID().toString().substring(0, 12);

        String userQuery = request.message().trim();
        List<ChatMessage> history = chatMessageRepository.findTop20BySessionIdOrderByCreatedAtAsc(sessionId);

        BigDecimal maxBudget = retriever.extractMaxBudget(userQuery);
        List<ScoredDocument> retrieved = retriever.retrieve(userQuery, authenticatedUserId, 4);
        LightweightLlmClient.GenerationResult generation = llmClient.generate(userQuery, retrieved, history, maxBudget);

        List<RagSourceDto> sources = retrieved.stream()
                .map(sd -> new RagSourceDto(
                        sd.document().id(),
                        sd.document().type(),
                        sd.document().title(),
                        Math.round(sd.score() * 100.0) / 100.0,
                        truncate(sd.document().content(), 140)
                ))
                .toList();

        List<ProductResponse> recommendedProducts = retrieved.stream()
                .filter(sd -> sd.document().product() != null)
                .filter(sd -> maxBudget == null || sd.document().product().getPrice().compareTo(maxBudget) <= 0)
                .limit(3)
                .map(sd -> productService.toResponse(sd.document().product()))
                .toList();

        ChatMessage userMsg = new ChatMessage();
        userMsg.setSessionId(sessionId);
        userMsg.setUserId(authenticatedUserId);
        userMsg.setRole("USER");
        userMsg.setContent(userQuery);
        chatMessageRepository.save(userMsg);

        String sourcesSummary = sources.stream()
                .map(s -> s.title() + " (" + Math.round(s.score() * 100) + "%)")
                .collect(Collectors.joining(", "));

        ChatMessage assistantMsg = new ChatMessage();
        assistantMsg.setSessionId(sessionId);
        assistantMsg.setUserId(authenticatedUserId);
        assistantMsg.setRole("ASSISTANT");
        assistantMsg.setContent(generation.reply());
        assistantMsg.setSourcesSummary(truncate(sourcesSummary, 580));
        chatMessageRepository.save(assistantMsg);

        return new ChatResponse(
                sessionId,
                generation.reply(),
                generation.engineUsed(),
                sources,
                recommendedProducts,
                LocalDateTime.now()
        );
    }

    @Transactional(readOnly = true)
    public List<ChatHistoryItemDto> getHistory(String sessionId) {
        return chatMessageRepository.findTop20BySessionIdOrderByCreatedAtAsc(sessionId).stream()
                .map(m -> new ChatHistoryItemDto(
                        m.getId(),
                        m.getRole(),
                        m.getContent(),
                        m.getSourcesSummary(),
                        m.getCreatedAt()
                ))
                .toList();
    }

    @Transactional
    public void clearHistory(String sessionId) {
        chatMessageRepository.deleteBySessionId(sessionId);
    }

    private String truncate(String text, int maxLen) {
        if (text == null || text.length() <= maxLen) return text;
        return text.substring(0, maxLen - 3) + "...";
    }
}
