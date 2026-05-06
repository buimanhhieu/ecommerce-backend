package com.ecommerce.ai_service.dto.gemini;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class GeminiPart {
    private String text;
    private GeminiFunctionCall functionCall;
    private GeminiFunctionResponse functionResponse;
}
