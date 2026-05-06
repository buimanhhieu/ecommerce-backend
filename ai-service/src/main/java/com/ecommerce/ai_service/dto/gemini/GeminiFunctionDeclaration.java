package com.ecommerce.ai_service.dto.gemini;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GeminiFunctionDeclaration {
    private String name;
    private String description;
    private Map<String, Object> parameters;
}
