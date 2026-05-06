package com.ecommerce.ai_service.dto.gemini;

import lombok.Data;

@Data
public class GeminiCandidate {
    private GeminiContent content;
    private String finishReason;
}
