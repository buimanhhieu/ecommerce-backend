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
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import com.ecommerce.user_service.service.S3Service;
import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final S3Service s3Service;

    private String resolveUserId(Principal principal, String headerUserId) {
        if (principal != null && principal.getName() != null) {
            return principal.getName();
        }
        if (headerUserId != null && !headerUserId.isEmpty()) {
            return headerUserId;
        }
        return null;
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getProfile(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(userService.getProfile(userId));
    }

    @PutMapping("/me")
    public ResponseEntity<UserResponse> updateProfile(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody UserProfileRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(userService.updateProfile(userId, request));
    }

    @PostMapping("/avatar")
    public ResponseEntity<String> uploadAvatar(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestParam("file") MultipartFile file) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        String imageUrl = userService.uploadAvatar(userId, file);
        return ResponseEntity.ok(imageUrl);
    }

    @PostMapping("/address")
    public ResponseEntity<AddressResponse> addAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @RequestBody AddressRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(userService.addAddress(userId, request));
    }

    @GetMapping("/address")
    public ResponseEntity<List<AddressResponse>> getAddresses(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(userService.getAddresses(userId));
    }

    @PutMapping("/address/{id}")
    public ResponseEntity<AddressResponse> updateAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable("id") Long addressId,
            @RequestBody AddressRequest request) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(userService.updateAddress(userId, addressId, request));
    }

    @DeleteMapping("/address/{id}")
    public ResponseEntity<Void> deleteAddress(
            Principal principal,
            @RequestHeader(value = "X-User-Id", required = false) String headerUserId,
            @PathVariable("id") Long addressId) {
        String userId = resolveUserId(principal, headerUserId);
        if (userId == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        userService.deleteAddress(userId, addressId);
        return ResponseEntity.noContent().build();
    }
}
