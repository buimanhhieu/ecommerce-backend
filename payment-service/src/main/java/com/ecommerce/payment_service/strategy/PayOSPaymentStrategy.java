package com.ecommerce.payment_service.strategy;

import com.ecommerce.payment_service.dto.PaymentRequest;
import com.ecommerce.payment_service.dto.PaymentResponse;
import org.springframework.stereotype.Component;

@Component("payosPaymentStrategy")
public class PayOSPaymentStrategy implements PaymentStrategy {

    @Override
    public PaymentResponse createPayment(PaymentRequest request) throws Exception {
        // Todo: Gọi PayOS SDK tạo link thanh toán QR
        return PaymentResponse.builder()
                .paymentIntentId("PAYOS_" + System.currentTimeMillis())
                .clientSecret("https://pay.payos.vn/web/...") // Giả lập
                .status("PENDING")
                .build();
    }

    @Override
    public void verifyWebhook(String payload, String signature) throws Exception {
        // Todo: Verify checksum từ PayOS Webhook
    }
}
