package com.roxilear.ecommerce.controller;

import com.roxilear.ecommerce.dto.ChatDtos.ChatHistoryItemDto;
import com.roxilear.ecommerce.dto.ChatDtos.ChatRequest;
import com.roxilear.ecommerce.dto.ChatDtos.ChatResponse;
import com.roxilear.ecommerce.security.AppUserDetails;
import com.roxilear.ecommerce.service.RagChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final RagChatService ragChatService;

    public ChatController(RagChatService ragChatService) {
        this.ragChatService = ragChatService;
    }

    @PostMapping
    public ResponseEntity<ChatResponse> sendMessage(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody ChatRequest request) {
        Long userId = principal != null ? principal.getId() : null;
        return ResponseEntity.ok(ragChatService.chat(request, userId));
    }

    @GetMapping("/history/{sessionId}")
    public ResponseEntity<List<ChatHistoryItemDto>> getHistory(@PathVariable String sessionId) {
        return ResponseEntity.ok(ragChatService.getHistory(sessionId));
    }

    @DeleteMapping("/history/{sessionId}")
    public ResponseEntity<Map<String, String>> clearHistory(@PathVariable String sessionId) {
        ragChatService.clearHistory(sessionId);
        return ResponseEntity.ok(Map.of("message", "Chat history cleared"));
    }
}
