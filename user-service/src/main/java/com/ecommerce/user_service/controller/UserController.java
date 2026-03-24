package com.ecommerce.user_service.controller;

import com.ecommerce.user_service.dto.AddressRequest;
import com.ecommerce.user_service.dto.AddressResponse;
import com.ecommerce.user_service.dto.UserProfileRequest;
import com.ecommerce.user_service.dto.UserResponse;
import com.ecommerce.user_service.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    private String resolveUserId(Principal principal, String headerUserId) {
        if (principal != null && principal.getName() != null) {
            return principal.getName();
        }
        if (headerUserId != null && !headerUserId.isEmpty()) {
            return headerUserId;
        }
        return "default-test-user-id";
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getProfile(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        String userId = resolveUserId(principal, headerUserId);
        return ResponseEntity.ok(userService.getProfile(userId));
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponse> updateProfile(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody UserProfileRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        return ResponseEntity.ok(userService.updateProfile(userId, request));
    }

    @PostMapping("/avatar")
    public ResponseEntity<String> uploadAvatar(HttpServletRequest request) {
        java.util.Enumeration<String> headerNames = request.getHeaderNames();
        StringBuilder sb = new StringBuilder();
        while (headerNames.hasMoreElements()) {
            String name = headerNames.nextElement();
            sb.append(name).append(": ").append(request.getHeader(name)).append("\n");
        }
        System.out.println("DEBUG HEADERS:\n" + sb.toString());
        return ResponseEntity.ok("Reached! Content-Type: " + request.getContentType());
    }

    @PostMapping("/address")
    public ResponseEntity<AddressResponse> addAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody AddressRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        return ResponseEntity.ok(userService.addAddress(userId, request));
    }

    @GetMapping("/address")
    public ResponseEntity<List<AddressResponse>> getAddresses(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        String userId = resolveUserId(principal, headerUserId);
        return ResponseEntity.ok(userService.getAddresses(userId));
    }

    @PutMapping("/address/{id}")
    public ResponseEntity<AddressResponse> updateAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable("id") Long addressId,
            @RequestBody AddressRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        return ResponseEntity.ok(userService.updateAddress(userId, addressId, request));
    }

    @DeleteMapping("/address/{id}")
    public ResponseEntity<Void> deleteAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable("id") Long addressId) {
        String userId = resolveUserId(principal, headerUserId);
        userService.deleteAddress(userId, addressId);
        return ResponseEntity.noContent().build();
    }
}
