package com.ecommerce.notification_service.kafka.consumer;

import com.ecommerce.notification_service.client.UserClient;
import com.ecommerce.notification_service.dto.request.NotificationRequest;
import com.ecommerce.notification_service.entity.NotificationType;
import com.ecommerce.notification_service.kafka.event.AdCampaignDecidedEvent;
import com.ecommerce.notification_service.kafka.event.OrderCreatedEvent;
import com.ecommerce.notification_service.kafka.event.OrderShippedEvent;
import com.ecommerce.notification_service.kafka.event.OrderStatusChangedEvent;
import com.ecommerce.notification_service.kafka.event.PaymentSuccessEvent;
import com.ecommerce.notification_service.kafka.event.ProductCreatedEvent;
import com.ecommerce.notification_service.kafka.event.SellerApplicationDecidedEvent;
import com.ecommerce.notification_service.kafka.event.UserBannedEvent;
import com.ecommerce.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationListener {

    private final NotificationService notificationService;
    private final JavaMailSender mailSender;
    private final UserClient userClient;

    // Lắng nghe sự kiện sản phẩm mới được đăng
    @KafkaListener(topics = "product_events", groupId = "notification-group")
    public void onProductCreated(ProductCreatedEvent event) {
        log.info("🛍️ [KAFKA] Nhận được sự kiện sản phẩm mới: {}", event.getName());
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getSellerId())
                        .type(NotificationType.PRODUCT_CREATED)
                        .title("Sản phẩm đã đăng thành công!")
                        .message("Sản phẩm '" + event.getName() + "' của bạn đã được đăng lên sàn.")
                        .build()
        );
    }

    // Lắng nghe sự kiện tạo đơn hàng
    @KafkaListener(topics = "order_created", groupId = "notification-group")
    public void onOrderCreated(OrderCreatedEvent event) {
        log.info("📦 [KAFKA] Nhận được sự kiện đơn hàng mới: {}", event.getOrderId());
        String shortId = event.getOrderId().substring(0, 8).toUpperCase();
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(NotificationType.ORDER_CREATED)
                        .title("Đặt hàng thành công!")
                        .message("Đơn hàng #" + shortId + " trị giá " + event.getTotalPrice() + " VND đã được tạo.")
                        .build()
        );
        sendStatusEmail(event.getUserId(), event.getOrderId(),
                "ZORA — Xác nhận đặt hàng thành công",
                "Đơn hàng #" + shortId + " trị giá " + event.getTotalPrice()
                        + " VND đã được tạo và đang chờ người bán xác nhận. Chúng tôi sẽ thông báo khi đơn hàng có cập nhật mới.");
    }

    // Lắng nghe sự kiện thanh toán thành công
    @KafkaListener(topics = "payment_success", groupId = "notification-group")
    public void onPaymentSuccess(PaymentSuccessEvent event) {
        log.info("💳 [KAFKA] Thanh toán thành công cho đơn: {}", event.getOrderId());
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(NotificationType.PAYMENT_SUCCESS)
                        .title("Thanh toán thành công!")
                        .message("Đơn hàng #" + event.getOrderId() + " đã được thanh toán " + event.getAmount() + " VND qua " + event.getMethod() + ".")
                        .build()
        );
    }

    // Lắng nghe sự kiện seller cập nhật trạng thái đơn hàng
    @KafkaListener(topics = "order_update", groupId = "notification-group")
    public void onOrderStatusChanged(OrderStatusChangedEvent event) {
        log.info("📋 [KAFKA] Trạng thái đơn hàng thay đổi: {} -> {}", event.getOrderId(), event.getStatus());
        String title;
        String message;
        NotificationType type = NotificationType.ORDER_STATUS_UPDATED;

        String shortId = event.getOrderId().substring(0, 8).toUpperCase();
        String emailSubject;
        String emailBody;

        switch (event.getStatus()) {
            case "CONFIRMED" -> {
                title = "Đơn hàng đã được xác nhận!";
                message = "Người bán đã xác nhận đơn hàng #" + shortId + ". Đơn hàng đang được chuẩn bị.";
                emailSubject = "ZORA — Đơn hàng đã được xác nhận";
                emailBody = "Người bán đã xác nhận đơn hàng #" + shortId
                        + " của bạn và đang chuẩn bị hàng để giao.";
            }
            case "SHIPPING" -> {
                title = "Đơn hàng đang được giao!";
                message = "Đơn hàng #" + shortId + " đã được giao cho đơn vị vận chuyển.";
                emailSubject = "ZORA — Đơn hàng đang được giao";
                emailBody = "Đơn hàng #" + shortId
                        + " của bạn đã được giao cho đơn vị vận chuyển và đang trên đường đến bạn.";
            }
            case "DELIVERED" -> {
                title = "Đơn hàng đã giao thành công!";
                message = "Đơn hàng #" + shortId + " đã được giao. Cảm ơn bạn đã mua hàng tại ZORA!";
                emailSubject = "ZORA — Đơn hàng đã giao thành công";
                emailBody = "Đơn hàng #" + shortId
                        + " của bạn đã được giao thành công. Hy vọng bạn hài lòng với sản phẩm. "
                        + "Đừng quên đánh giá để giúp shop và những người mua khác nhé!";
            }
            case "CANCELLED" -> {
                title = "Đơn hàng đã bị hủy";
                message = "Đơn hàng #" + shortId + " đã bị hủy.";
                emailSubject = "ZORA — Đơn hàng đã bị hủy";
                emailBody = "Đơn hàng #" + shortId
                        + " của bạn đã bị hủy. Nếu có sai sót, vui lòng liên hệ với chúng tôi qua support@zora.vn.";
            }
            default -> { return; }
        }

        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(type)
                        .title(title)
                        .message(message)
                        .build()
        );

        sendStatusEmail(event.getUserId(), event.getOrderId(), emailSubject, emailBody);
    }

    private void sendStatusEmail(String userId, String orderId, String subject, String body) {
        UserClient.UserInfo user = userClient.getById(userId);
        if (user == null || user.email() == null) {
            log.warn("Không gửi được email cho đơn {}: không tìm thấy email user {}", orderId, userId);
            return;
        }
        try {
            SimpleMailMessage mail = new SimpleMailMessage();
            mail.setTo(user.email());
            mail.setSubject(subject);
            mail.setText("Xin chào " + (user.fullName() != null ? user.fullName() : "bạn") + ",\n\n"
                    + body + "\n\n"
                    + "Bạn có thể theo dõi đơn hàng tại mục \"Đơn hàng của tôi\" trên ZORA.\n\n"
                    + "Cảm ơn bạn đã mua sắm tại ZORA!\n\nTrân trọng,\nĐội ngũ ZORA");
            mailSender.send(mail);
            log.info("[EMAIL] Đã gửi email \"{}\" cho đơn {} tới {}", subject, orderId, user.email());
        } catch (Exception e) {
            log.error("[EMAIL] Gửi email cho đơn {} thất bại: {}", orderId, e.getMessage());
        }
    }

    // Lắng nghe sự kiện đơn hàng được giao đi
    @KafkaListener(topics = "order_shipped", groupId = "notification-group")
    public void onOrderShipped(OrderShippedEvent event) {
        log.info("🚚 [KAFKA] Đơn hàng đang giao: {}", event.getOrderId());
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(NotificationType.ORDER_SHIPPED)
                        .title("Đơn hàng đang được giao!")
                        .message("Đơn hàng #" + event.getOrderId() +
                                " đang được giao bởi " + event.getCarrier() +
                                ". Mã vận đơn: " + event.getShippingCode())
                        .build()
        );
    }

    @KafkaListener(topics = "seller_application_decided", groupId = "notification-group")
    public void onSellerApplicationDecided(SellerApplicationDecidedEvent event) {
        log.info("[KAFKA] Seller application decided: userId={} status={}", event.getUserId(), event.getStatus());
        boolean approved = "APPROVED".equals(event.getStatus());
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(approved
                                ? NotificationType.SELLER_APPLICATION_APPROVED
                                : NotificationType.SELLER_APPLICATION_REJECTED)
                        .title(approved
                                ? "Đơn đăng ký Seller đã được duyệt!"
                                : "Đơn đăng ký Seller chưa được chấp thuận")
                        .message(approved
                                ? "Shop \"" + event.getShopName() + "\" của bạn đã được duyệt. Bắt đầu đăng sản phẩm ngay!"
                                : "Đơn đăng ký shop \"" + event.getShopName() + "\" bị từ chối. Lý do: "
                                        + (event.getReason() != null ? event.getReason() : "Không đáp ứng yêu cầu"))
                        .build()
        );
    }

    @KafkaListener(topics = "ad_campaign_decided", groupId = "notification-group")
    public void onAdCampaignDecided(AdCampaignDecidedEvent event) {
        log.info("[KAFKA] AdCampaign {} → {}", event.getCampaignId(), event.getStatus());
        boolean approved = "APPROVED".equals(event.getStatus());

        String title = approved
                ? "Chiến dịch quảng cáo đã được duyệt!"
                : "Chiến dịch quảng cáo bị từ chối";
        String msg = approved
                ? "Banner \"" + event.getTitle() + "\" của bạn đã được duyệt và đang hiển thị trên trang chủ."
                : "Banner \"" + event.getTitle() + "\" bị từ chối."
                        + (event.getReason() != null ? " Lý do: " + event.getReason() : "");

        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getSellerId())
                        .type(approved ? NotificationType.AD_CAMPAIGN_APPROVED : NotificationType.AD_CAMPAIGN_REJECTED)
                        .title(title)
                        .message(msg)
                        .build()
        );

        sendStatusEmail(event.getSellerId(), event.getCampaignId(),
                approved
                        ? "ZORA — Chiến dịch quảng cáo đã được duyệt"
                        : "ZORA — Chiến dịch quảng cáo bị từ chối",
                approved
                        ? "Chiến dịch banner \"" + event.getTitle() + "\" của bạn đã được duyệt. "
                                + "Banner sẽ hiển thị trên trang chủ ZORA trong khoảng thời gian đã đăng ký."
                        : "Chiến dịch banner \"" + event.getTitle() + "\" của bạn không được duyệt."
                                + (event.getReason() != null ? "\nLý do: " + event.getReason() : "")
                                + "\n\nBạn có thể chỉnh sửa nội dung và gửi lại chiến dịch khác."
        );
    }

    @KafkaListener(topics = "user_banned", groupId = "notification-group")
    public void onUserBanned(UserBannedEvent event) {
        log.info("[KAFKA] User banned: userId={} email={}", event.getUserId(), event.getEmail());

        // 1. In-app notification (also pushes via STOMP WebSocket)
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(NotificationType.ACCOUNT_BANNED)
                        .title("Tài khoản của bạn đã bị khóa")
                        .message("Quản trị viên đã khóa tài khoản của bạn."
                                + (event.getReason() != null ? " Lý do: " + event.getReason() : ""))
                        .build()
        );

        // 2. Email notification
        if (event.getEmail() != null) {
            try {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setTo(event.getEmail());
                mail.setSubject("ZORA — Tài khoản của bạn đã bị khóa");
                mail.setText("Xin chào " + (event.getName() != null ? event.getName() : "bạn") + ",\n\n"
                        + "Tài khoản ZORA của bạn đã bị khóa bởi quản trị viên.\n"
                        + (event.getReason() != null ? "Lý do: " + event.getReason() + "\n" : "")
                        + "\nNếu bạn cho rằng đây là sự nhầm lẫn, vui lòng liên hệ support@zora.vn.\n\n"
                        + "Trân trọng,\nĐội ngũ ZORA");
                mailSender.send(mail);
                log.info("[EMAIL] Ban notification sent to {}", event.getEmail());
            } catch (Exception e) {
                log.error("[EMAIL] Failed to send ban email to {}: {}", event.getEmail(), e.getMessage());
            }
        }
    }

}
