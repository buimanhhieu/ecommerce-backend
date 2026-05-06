package com.ecommerce.ai_service.dto.gemini;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GeminiChatRequest {
    private SystemInstruction systemInstruction;
    private List<GeminiContent> contents;
    private List<GeminiTool> tools;
    private GenerationConfig generationConfig;
}
