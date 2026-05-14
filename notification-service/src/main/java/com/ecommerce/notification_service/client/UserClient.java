package com.ecommerce.notification_service.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class UserClient {

    private final RestTemplate restTemplate;

    @Value("${services.user-url:http://user-service:8082}")
    private String userServiceUrl;

    public UserInfo getById(String userId) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = restTemplate.getForObject(
                    userServiceUrl + "/users/" + userId, Map.class);
            if (body == null) return null;
            return new UserInfo(
                    (String) body.get("email"),
                    (String) body.get("fullName")
            );
        } catch (Exception e) {
            log.warn("Không lấy được thông tin user {}: {}", userId, e.getMessage());
            return null;
        }
    }

    public record UserInfo(String email, String fullName) {}
}
