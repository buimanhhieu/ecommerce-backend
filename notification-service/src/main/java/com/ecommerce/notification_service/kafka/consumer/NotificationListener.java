package com.ecommerce.notification_service.kafka.consumer;

import com.ecommerce.notification_service.dto.request.NotificationRequest;
import com.ecommerce.notification_service.entity.NotificationType;
import com.ecommerce.notification_service.kafka.event.OrderCreatedEvent;
import com.ecommerce.notification_service.kafka.event.OrderShippedEvent;
import com.ecommerce.notification_service.kafka.event.PaymentSuccessEvent;
import com.ecommerce.notification_service.kafka.event.ProductCreatedEvent;
import com.ecommerce.notification_service.kafka.event.SellerApplicationDecidedEvent;
import com.ecommerce.notification_service.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationListener {

    private final NotificationService notificationService;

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
        notificationService.createAndSaveNotification(
                NotificationRequest.builder()
                        .userId(event.getUserId())
                        .type(NotificationType.ORDER_CREATED)
                        .title("Đặt hàng thành công!")
                        .message("Đơn hàng #" + event.getOrderId() + " trị giá " + event.getTotalPrice() + " VND đã được tạo.")
                        .build()
        );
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

}
