package com.ecommerce.ai_service.controller;

import com.ecommerce.ai_service.config.AIProperties;
import com.ecommerce.ai_service.dto.request.ChatRequest;
import com.ecommerce.ai_service.dto.response.ChatResponse;
import com.ecommerce.ai_service.dto.response.HealthResponse;
import com.ecommerce.ai_service.entity.AIConversation;
import com.ecommerce.ai_service.service.AIChatService;
import com.ecommerce.ai_service.service.HistoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.concurrent.Executor;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
@Slf4j
public class AIChatController {

    private final AIChatService aiChatService;
    private final HistoryService historyService;
    private final AIProperties aiProperties;
    private final Executor sseExecutor;

    @PostMapping("/chat")
    public ResponseEntity<ChatResponse> chat(
            @Valid @RequestBody ChatRequest request,
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader(value = "X-Role", defaultValue = "USER") String role) {
        log.info("[AI_CHAT] POST /chat userId={} role={}", userId, role);
        ChatResponse response = aiChatService.chat(request, userId, role);
        return ResponseEntity.ok(response);
    }

    @GetMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamChat(
            @RequestParam String message,
            @RequestParam(required = false) String conversationId,
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader(value = "X-Role", defaultValue = "USER") String role) {
        log.info("[AI_CHAT] GET /chat/stream userId={} role={}", userId, role);

        SseEmitter emitter = new SseEmitter(90_000L);

        sseExecutor.execute(() -> {
            try {
                ChatRequest req = new ChatRequest();
                req.setMessage(message);
                req.setConversationId(conversationId);

                aiChatService.streamChat(req, userId, role)
                        .subscribe(
                                token -> {
                                    try {
                                        emitter.send(SseEmitter.event().data(token));
                                    } catch (Exception e) {
                                        emitter.completeWithError(e);
                                    }
                                },
                                emitter::completeWithError,
                                emitter::complete
                        );
            } catch (Exception e) {
                log.error("[AI_CHAT] Stream error userId={}: {}", userId, e.getMessage());
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    @GetMapping("/history")
    public ResponseEntity<List<AIConversation>> getHistory(
            @RequestHeader("X-User-Id") String userId) {
        return ResponseEntity.ok(historyService.getUserConversations(userId));
    }

    @DeleteMapping("/history")
    public ResponseEntity<Void> deleteHistory(
            @RequestHeader("X-User-Id") String userId) {
        log.info("[AI_CHAT] DELETE /history userId={}", userId);
        historyService.deleteUserHistory(userId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(HealthResponse.builder()
                .serviceUp(true)
                .aiEnabled(aiProperties.isEnabled())
                .historyEnabled(aiProperties.isHistoryEnabled())
                .toolCallEnabled(aiProperties.isToolCallEnabled())
                .model(aiProperties.getGemini().getModel())
                .build());
    }
}
