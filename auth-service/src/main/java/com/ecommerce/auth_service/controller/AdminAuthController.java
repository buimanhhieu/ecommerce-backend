package com.ecommerce.auth_service.controller;

import com.ecommerce.auth_service.entity.User;
import com.ecommerce.auth_service.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/auth/internal")
@RequiredArgsConstructor
@Slf4j
public class AdminAuthController {

    private final UserRepository userRepository;

    // Internal endpoint — called by user-service when admin approves/changes role.
    // Not exposed through gateway (/auth/internal/** has no gateway route).
    @PatchMapping("/users/{userId}/role")
    public ResponseEntity<Void> updateRole(
            @PathVariable String userId,
            @RequestBody Map<String, String> body) {
        String newRole = body.get("role");
        if (newRole == null || newRole.isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        List<String> allowed = List.of("USER", "SELLER", "ADMIN");
        if (!allowed.contains(newRole.toUpperCase())) {
            return ResponseEntity.badRequest().build();
        }
        return userRepository.findById(userId).map(user -> {
            user.setRole(newRole.toUpperCase());
            userRepository.save(user);
            log.info("[ADMIN_AUTH] userId={} role changed to {}", userId, newRole);
            return ResponseEntity.ok().<Void>build();
        }).orElse(ResponseEntity.notFound().build());
    }
}
