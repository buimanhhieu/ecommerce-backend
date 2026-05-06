package com.ecommerce.ai_service.client;

import com.ecommerce.ai_service.config.AIProperties;
import com.ecommerce.ai_service.dto.gemini.GeminiChatRequest;
import com.ecommerce.ai_service.dto.gemini.GeminiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;

import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class GeminiClient {

    private final WebClient geminiWebClient;
    private final AIProperties aiProperties;
    private final ObjectMapper objectMapper;

    // Retry handles 429 with exponential backoff (5s → 10s → 20s)
    // CircuitBreaker handles true failures (timeout, 5xx) — 429 is ignored via config
    @Retry(name = "gemini", fallbackMethod = "generateFallback")
    @CircuitBreaker(name = "gemini", fallbackMethod = "generateFallback")
    public GeminiResponse generateContent(GeminiChatRequest request) {
        String model = aiProperties.getGemini().getModel();
        String apiKey = aiProperties.getGemini().getApiKey();
        int timeout = aiProperties.getGemini().getTimeoutSeconds();

        return geminiWebClient.post()
                .uri("/models/{model}:generateContent?key={key}", model, apiKey)
                .bodyValue(request)
                .retrieve()
                .bodyToMono(GeminiResponse.class)
                .timeout(Duration.ofSeconds(timeout))
                .block();
    }

    public GeminiResponse generateFallback(GeminiChatRequest request, Throwable t) {
        if (t instanceof WebClientResponseException e && e.getStatusCode().value() == 429) {
            log.warn("[AI_CHAT] Gemini rate limited (429) — all retries exhausted");
        } else {
            log.error("[AI_CHAT] Gemini unavailable: {}", t.getMessage());
        }
        return null;
    }

    // Streaming — returns Flux of text tokens parsed from SSE chunks
    public Flux<String> streamContent(GeminiChatRequest request) {
        String model = aiProperties.getGemini().getModel();
        String apiKey = aiProperties.getGemini().getApiKey();

        return geminiWebClient.post()
                .uri("/models/{model}:streamGenerateContent?alt=sse&key={key}", model, apiKey)
                .bodyValue(request)
                .retrieve()
                .bodyToFlux(String.class)
                .filter(line -> line.startsWith("data: "))
                .map(line -> line.substring(6).trim())
                .filter(json -> !json.isBlank() && !json.equals("[DONE]"))
                .mapNotNull(json -> {
                    try {
                        GeminiResponse resp = objectMapper.readValue(json, GeminiResponse.class);
                        if (resp.getCandidates() == null || resp.getCandidates().isEmpty()) return null;
                        var content = resp.getCandidates().get(0).getContent();
                        if (content == null || content.getParts() == null || content.getParts().isEmpty()) return null;
                        return content.getParts().get(0).getText();
                    } catch (Exception e) {
                        return null;
                    }
                })
                .filter(text -> text != null && !text.isEmpty());
    }
}
