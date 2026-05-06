package com.ecommerce.ai_service.dto.gemini;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GenerationConfig {
    private Double temperature;
    private Integer maxOutputTokens;
}
