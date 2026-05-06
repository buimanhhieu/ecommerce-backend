package com.ecommerce.ai_service.service;

import com.ecommerce.ai_service.client.GeminiClient;
import com.ecommerce.ai_service.config.AIProperties;
import com.ecommerce.ai_service.dto.gemini.*;
import com.ecommerce.ai_service.dto.request.ChatRequest;
import com.ecommerce.ai_service.dto.response.ChatResponse;
import com.ecommerce.ai_service.dto.tool.ToolResult;
import com.ecommerce.ai_service.exception.DailyLimitExceededException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class AIChatService {

    private final GeminiClient geminiClient;
    private final HistoryService historyService;
    private final PromptBuilderService promptBuilderService;
    private final ToolExecutionService toolExecutionService;
    private final RagService ragService;
    private final AIProperties aiProperties;
    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    private static final String FALLBACK_REPLY = "Xin lỗi, tôi đang gặp sự cố kỹ thuật. Vui lòng thử lại sau.";
    private static final String RATE_LIMIT_REPLY = "AI đang bận xử lý nhiều yêu cầu, vui lòng thử lại sau 1 phút.";

    public ChatResponse chat(ChatRequest request, String userId, String role) {
        if (!aiProperties.isEnabled()) {
            return ChatResponse.builder()
                    .conversationId(request.getConversationId())
                    .reply("AI chat hiện không khả dụng.")
                    .build();
        }

        // Idempotency: return cached response if same requestId was already processed
        ChatResponse cached = getCachedResponse(request.getRequestId());
        if (cached != null) {
            log.info("[AI_CHAT] Returning cached response for requestId={}", request.getRequestId());
            return cached;
        }

        // Daily limit per user
        checkDailyLimit(userId);

        String convId = resolveConversationId(request.getConversationId(), userId);
        List<GeminiContent> contents = buildInitialContents(request.getMessage(), convId);
        SystemInstruction sysInst = buildSystemInstruction(role, request.getMessage());
        List<GeminiTool> tools = buildTools(role);

        List<String> toolsUsed = new ArrayList<>();
        Map<String, Object> richData = null;
        String finalReply = null;

        int maxCalls = aiProperties.isToolCallEnabled() ? aiProperties.getMaxToolCalls() : 0;

        for (int i = 0; i <= maxCalls; i++) {
            boolean isLastIteration = (i == maxCalls);
            GeminiChatRequest geminiReq = GeminiChatRequest.builder()
                    .systemInstruction(sysInst)
                    .contents(contents)
                    .tools(isLastIteration ? null : tools) // no tools on final forced call
                    .build();

            GeminiResponse resp = geminiClient.generateContent(geminiReq);
            if (resp == null) {
                finalReply = RATE_LIMIT_REPLY;
                break;
            }
            if (resp.getCandidates() == null || resp.getCandidates().isEmpty()) {
                finalReply = FALLBACK_REPLY;
                break;
            }

            GeminiContent modelContent = resp.getCandidates().get(0).getContent();
            if (modelContent == null || modelContent.getParts() == null || modelContent.getParts().isEmpty()) {
                finalReply = FALLBACK_REPLY;
                break;
            }
            contents.add(modelContent);

            GeminiPart firstPart = modelContent.getParts().get(0);
            if (firstPart.getFunctionCall() != null && !isLastIteration) {
                GeminiFunctionCall fc = firstPart.getFunctionCall();
                log.info("[AI_CHAT] Tool call: {} userId={}", fc.getName(), userId);
                toolsUsed.add(fc.getName());

                ToolResult result = toolExecutionService.execute(fc.getName(), fc.getArgs(), userId, role);
                richData = result.getData();

                contents.add(GeminiContent.builder()
                        .role("user")
                        .parts(List.of(GeminiPart.builder()
                                .functionResponse(GeminiFunctionResponse.builder()
                                        .name(fc.getName())
                                        .response(result.getData())
                                        .build())
                                .build()))
                        .build());
            } else {
                finalReply = firstPart.getText();
                break;
            }
        }

        if (finalReply == null) finalReply = FALLBACK_REPLY;

        historyService.saveAsync(convId, userId, role, request.getMessage(), finalReply, richData);

        ChatResponse response = ChatResponse.builder()
                .conversationId(convId)
                .reply(finalReply)
                .toolsUsed(toolsUsed.isEmpty() ? null : toolsUsed)
                .richData(richData)
                .build();

        cacheResponse(request.getRequestId(), response);
        return response;
    }

    // Resolves tool calls synchronously first, then returns a Flux<String> of text tokens
    public Flux<String> streamChat(ChatRequest request, String userId, String role) {
        if (!aiProperties.isEnabled()) {
            return Flux.just("AI chat hiện không khả dụng.");
        }

        // Daily limit checked before streaming begins (throws synchronously — caller handles)
        checkDailyLimit(userId);

        String convId = resolveConversationId(request.getConversationId(), userId);
        List<GeminiContent> contents = buildInitialContents(request.getMessage(), convId);
        SystemInstruction sysInst = buildSystemInstruction(role, request.getMessage());
        List<GeminiTool> tools = buildTools(role);

        // Resolve all tool calls synchronously before streaming
        int maxCalls = aiProperties.isToolCallEnabled() ? aiProperties.getMaxToolCalls() : 0;
        for (int i = 0; i < maxCalls; i++) {
            GeminiChatRequest probe = GeminiChatRequest.builder()
                    .systemInstruction(sysInst)
                    .contents(contents)
                    .tools(tools)
                    .build();

            GeminiResponse resp = geminiClient.generateContent(probe);
            if (resp == null || resp.getCandidates() == null || resp.getCandidates().isEmpty()) break;

            GeminiContent modelContent = resp.getCandidates().get(0).getContent();
            if (modelContent == null || modelContent.getParts() == null || modelContent.getParts().isEmpty()) break;

            GeminiPart firstPart = modelContent.getParts().get(0);
            if (firstPart.getFunctionCall() == null) break; // text response — stream final answer instead

            contents.add(modelContent);
            GeminiFunctionCall fc = firstPart.getFunctionCall();
            log.info("[AI_CHAT] Stream tool call: {} userId={}", fc.getName(), userId);

            ToolResult result = toolExecutionService.execute(fc.getName(), fc.getArgs(), userId, role);
            contents.add(GeminiContent.builder()
                    .role("user")
                    .parts(List.of(GeminiPart.builder()
                            .functionResponse(GeminiFunctionResponse.builder()
                                    .name(fc.getName())
                                    .response(result.getData())
                                    .build())
                            .build()))
                    .build());
        }

        GeminiChatRequest streamReq = GeminiChatRequest.builder()
                .systemInstruction(sysInst)
                .contents(contents)
                .build();

        StringBuilder fullReply = new StringBuilder();
        String finalConvId = convId;
        String userMessage = request.getMessage();

        return geminiClient.streamContent(streamReq)
                .doOnNext(fullReply::append)
                .doOnComplete(() ->
                        historyService.saveAsync(finalConvId, userId, role, userMessage, fullReply.toString(), null))
                .onErrorReturn(FALLBACK_REPLY);
    }

    // Increment daily counter; throws DailyLimitExceededException if over limit
    private void checkDailyLimit(String userId) {
        int limit = aiProperties.getMaxRequestsPerDayPerUser();
        String key = "ai:daily:" + userId + ":" + LocalDate.now();
        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1) {
            redisTemplate.expire(key, Duration.ofDays(2)); // 2-day TTL ensures key clears even if checked near midnight
        }
        if (count != null && count > limit) {
            log.warn("[AI_CHAT] Daily limit exceeded: userId={} count={}", userId, count);
            throw new DailyLimitExceededException(limit);
        }
    }

    private ChatResponse getCachedResponse(String requestId) {
        if (requestId == null || requestId.isBlank()) return null;
        try {
            String json = redisTemplate.opsForValue().get("ai:idem:" + requestId);
            return json != null ? objectMapper.readValue(json, ChatResponse.class) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void cacheResponse(String requestId, ChatResponse response) {
        if (requestId == null || requestId.isBlank()) return;
        try {
            String json = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue().set("ai:idem:" + requestId, json, Duration.ofSeconds(60));
        } catch (Exception e) {
            log.warn("[AI_CHAT] Failed to cache idempotency response: {}", e.getMessage());
        }
    }

    private String resolveConversationId(String requestedId, String userId) {
        return (requestedId != null && !requestedId.isBlank())
                ? requestedId
                : historyService.newConversationId(userId);
    }

    private List<GeminiContent> buildInitialContents(String userMessage, String convId) {
        List<GeminiContent> contents = new ArrayList<>();
        if (aiProperties.isHistoryEnabled()) {
            contents.addAll(historyService.loadHistory(convId, aiProperties.getMaxHistoryMessages()));
        }
        contents.add(GeminiContent.builder()
                .role("user")
                .parts(List.of(GeminiPart.builder().text(userMessage).build()))
                .build());
        return contents;
    }

    private SystemInstruction buildSystemInstruction(String role, String userMessage) {
        String basePrompt = promptBuilderService.buildSystemPrompt(role);
        String ragContext = ragService.findRelevantContext(userMessage);
        String fullPrompt = ragContext.isBlank()
                ? basePrompt
                : basePrompt + "\n\n--- Thông tin tham khảo từ ZORA ---\n" + ragContext + "\n--- Hết thông tin tham khảo ---";
        return SystemInstruction.builder()
                .parts(List.of(GeminiPart.builder().text(fullPrompt).build()))
                .build();
    }

    private List<GeminiTool> buildTools(String role) {
        if (!aiProperties.isToolCallEnabled()) return null;
        return List.of(GeminiTool.builder()
                .functionDeclarations(toolExecutionService.getToolsForRole(role))
                .build());
    }
}
