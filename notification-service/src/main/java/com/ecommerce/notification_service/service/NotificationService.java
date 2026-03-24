package com.ecommerce.notification_service.service;

import com.ecommerce.notification_service.dto.request.NotificationRequest;
import com.ecommerce.notification_service.dto.response.NotificationResponse;

import java.util.List;

public interface NotificationService {
    void createAndSaveNotification(NotificationRequest request);
    List<NotificationResponse> getMyNotifications(String userId);
    long countUnread(String userId);
    void markAsRead(String id);
}
