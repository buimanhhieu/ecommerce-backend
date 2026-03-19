package com.ecommerce.notification_service.repository;

import com.ecommerce.notification_service.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, String> {

    // Tìm danh sách thông báo của một người dùng, sắp xếp cái mới nhất lên trên đầu
    List<Notification> findByUserIdOrderByCreatedAtDesc(String userId);

    // Đếm số lượng thông báo chưa đọc (nếu sau này bạn muốn hiện số 1, 2, 3... trên App)
    long countByUserIdAndIsReadFalse(String userId);
}
