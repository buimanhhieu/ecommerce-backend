package com.ecommerce.notification_service.controller;

import com.ecommerce.notification_service.dto.request.NotificationRequest;
import com.ecommerce.notification_service.dto.response.NotificationResponse;
import com.ecommerce.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/notifications")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:5173", maxAge = 3600)
public class NotificationController {

    private final NotificationService notificationService;

    // Lấy danh sách thông báo của người dùng
    // GET /notifications (userId lấy từ X-User-Id header được inject bởi Gateway)
    @GetMapping
    public ResponseEntity<Map<String, Object>> getMyNotifications(@RequestHeader("X-User-Id") String userId) {
        List<NotificationResponse> notifications = notificationService.getMyNotifications(userId);
        long unreadCount = notificationService.countUnread(userId);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("data", notifications);
        response.put("unreadCount", unreadCount);
        return ResponseEntity.ok(response);
    }

    // Đánh dấu đã đọc
    // PUT /notifications/{id}/read
    @PutMapping("/{id}/read")
    public ResponseEntity<Map<String, Object>> markAsRead(@PathVariable String id) {
        notificationService.markAsRead(id);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Đã đánh dấu đã đọc!");
        return ResponseEntity.ok(response);
    }

    // Tạo thông báo thủ công (Admin/System dùng)
    // POST /notifications
    @PostMapping
    public ResponseEntity<Map<String, Object>> sendNotification(@RequestBody NotificationRequest request) {
        notificationService.createAndSaveNotification(request);

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("message", "Thông báo đã được gửi!");
        return ResponseEntity.ok(response);
    }
}
