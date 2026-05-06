package com.ecommerce.ai_service.service;

import com.ecommerce.ai_service.dto.gemini.GeminiContent;
import com.ecommerce.ai_service.dto.gemini.GeminiPart;
import com.ecommerce.ai_service.entity.AIConversation;
import com.ecommerce.ai_service.entity.AIMessage;
import com.ecommerce.ai_service.repository.AIConversationRepository;
import com.ecommerce.ai_service.repository.AIMessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class HistoryService {

    private final AIConversationRepository conversationRepository;
    private final AIMessageRepository messageRepository;
    private final ObjectMapper objectMapper;

    // Load last N messages as Gemini content format for context
    public List<GeminiContent> loadHistory(String conversationId, int limit) {
        if (conversationId == null || conversationId.isBlank()) return new ArrayList<>();
        try {
            return messageRepository
                    .findByConversationIdOrderByCreatedAtAsc(conversationId, PageRequest.of(0, limit))
                    .stream()
                    .map(msg -> GeminiContent.builder()
                            .role("USER".equals(msg.getSenderType()) ? "user" : "model")
                            .parts(List.of(GeminiPart.builder().text(msg.getContent()).build()))
                            .build())
                    .collect(Collectors.toList());
        } catch (Exception e) {
            log.warn("[AI_CHAT] loadHistory failed for {}: {}", conversationId, e.getMessage());
            return new ArrayList<>();
        }
    }

    @Transactional
    public List<AIConversation> getUserConversations(String userId) {
        return conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
    }

    // Best-effort save — called async so caller is not blocked
    @Async
    @Transactional
    public void saveAsync(String conversationId, String userId, String role,
                          String userMessage, String assistantReply, Map<String, Object> richData) {
        try {
            // Ensure conversation exists
            if (!conversationRepository.existsById(conversationId)) {
                String title = userMessage.length() > 60
                        ? userMessage.substring(0, 60) + "…"
                        : userMessage;
                conversationRepository.save(AIConversation.builder()
                        .id(conversationId)
                        .userId(userId)
                        .roleAtTime(role)
                        .title(title)
                        .build());
            }

            // Save user message
            messageRepository.save(AIMessage.builder()
                    .conversationId(conversationId)
                    .senderType("USER")
                    .roleAtTime(role)
                    .content(userMessage)
                    .build());

            // Save assistant reply
            String richDataJson = null;
            if (richData != null && !richData.isEmpty()) {
                try { richDataJson = objectMapper.writeValueAsString(richData); } catch (Exception ignored) {}
            }
            messageRepository.save(AIMessage.builder()
                    .conversationId(conversationId)
                    .senderType("ASSISTANT")
                    .roleAtTime(role)
                    .content(assistantReply)
                    .richDataJson(richDataJson)
                    .build());
        } catch (Exception e) {
            log.warn("[AI_CHAT] saveAsync failed for {}: {}", conversationId, e.getMessage());
        }
    }

    @Transactional
    public void deleteUserHistory(String userId) {
        List<AIConversation> convs = conversationRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        for (AIConversation conv : convs) {
            messageRepository.deleteByConversationId(conv.getId());
        }
        conversationRepository.deleteByUserId(userId);
    }

    public String newConversationId(String userId) {
        return "AI#" + userId + "#" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
