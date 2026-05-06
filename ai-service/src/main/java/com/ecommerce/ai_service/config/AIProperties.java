package com.ecommerce.ai_service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "ai")
@Data
public class AIProperties {
    private Gemini gemini = new Gemini();
    private boolean enabled = true;
    private boolean historyEnabled = true;
    private boolean toolCallEnabled = true;
    private int maxToolCalls = 3;
    private int maxHistoryMessages = 10;
    private int maxMessageLength = 2000;
    private int maxRequestsPerDayPerUser = 50;

    @Data
    public static class Gemini {
        private String apiKey;
        private String model = "gemini-2.0-flash";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private int timeoutSeconds = 30;
    }
}
