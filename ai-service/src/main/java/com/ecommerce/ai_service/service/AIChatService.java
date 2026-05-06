package com.ecommerce.ai_service.service;

import com.ecommerce.ai_service.client.GeminiClient;
import com.ecommerce.ai_service.config.AIProperties;
import com.ecommerce.ai_service.dto.gemini.*;
import com.ecommerce.ai_service.dto.request.ChatRequest;
import com.ecommerce.ai_service.dto.response.ChatResponse;
import com.ecommerce.ai_service.dto.tool.ToolResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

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
    private final AIProperties aiProperties;

    private static final String FALLBACK_REPLY = "Xin lỗi, tôi đang gặp sự cố kỹ thuật. Vui lòng thử lại sau.";

    public ChatResponse chat(ChatRequest request, String userId, String role) {
        if (!aiProperties.isEnabled()) {
            return ChatResponse.builder()
                    .conversationId(request.getConversationId())
                    .reply("AI chat hiện không khả dụng.")
                    .build();
        }

        String convId = resolveConversationId(request.getConversationId(), userId);
        List<GeminiContent> contents = buildInitialContents(request.getMessage(), convId);
        SystemInstruction sysInst = buildSystemInstruction(role);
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
            if (resp == null || resp.getCandidates() == null || resp.getCandidates().isEmpty()) {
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

        return ChatResponse.builder()
                .conversationId(convId)
                .reply(finalReply)
                .toolsUsed(toolsUsed.isEmpty() ? null : toolsUsed)
                .richData(richData)
                .build();
    }

    // Resolves tool calls synchronously, then returns a Flux<String> of text tokens
    public Flux<String> streamChat(ChatRequest request, String userId, String role) {
        if (!aiProperties.isEnabled()) {
            return Flux.just("AI chat hiện không khả dụng.");
        }

        String convId = resolveConversationId(request.getConversationId(), userId);
        List<GeminiContent> contents = buildInitialContents(request.getMessage(), convId);
        SystemInstruction sysInst = buildSystemInstruction(role);
        List<GeminiTool> tools = buildTools(role);

        // Resolve tool calls synchronously before streaming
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
                .build(); // no tools on final streaming call

        StringBuilder fullReply = new StringBuilder();
        String finalConvId = convId;
        String userMessage = request.getMessage();

        return geminiClient.streamContent(streamReq)
                .doOnNext(fullReply::append)
                .doOnComplete(() ->
                        historyService.saveAsync(finalConvId, userId, role, userMessage, fullReply.toString(), null))
                .onErrorReturn(FALLBACK_REPLY);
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

    private SystemInstruction buildSystemInstruction(String role) {
        return SystemInstruction.builder()
                .parts(List.of(GeminiPart.builder()
                        .text(promptBuilderService.buildSystemPrompt(role))
                        .build()))
                .build();
    }

    private List<GeminiTool> buildTools(String role) {
        if (!aiProperties.isToolCallEnabled()) return null;
        return List.of(GeminiTool.builder()
                .functionDeclarations(toolExecutionService.getToolsForRole(role))
                .build());
    }
}
