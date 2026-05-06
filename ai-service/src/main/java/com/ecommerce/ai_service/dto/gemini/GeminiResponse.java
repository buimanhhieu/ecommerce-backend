package com.ecommerce.ai_service.dto.gemini;

import lombok.Data;

import java.util.List;

@Data
public class GeminiResponse {
    private List<GeminiCandidate> candidates;
}
