package com.roxilear.ecommerce.dto;

import com.roxilear.ecommerce.dto.CatalogDtos.ProductResponse;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public class ChatDtos {

    public record ChatRequest(
            @NotBlank(message = "Message cannot be empty")
            @Size(max = 1000, message = "Message is too long")
            String message,

            @Size(max = 80)
            String sessionId
    ) {}

    public record RagSourceDto(
            String id,
            String type,
            String title,
            double score,
            String snippet
    ) {}

    public record ChatResponse(
            String sessionId,
            String reply,
            String engineUsed,
            List<RagSourceDto> sources,
            List<ProductResponse> recommendedProducts,
            LocalDateTime timestamp
    ) {}

    public record ChatHistoryItemDto(
            Long id,
            String role,
            String content,
            String sourcesSummary,
            LocalDateTime createdAt
    ) {}
}
