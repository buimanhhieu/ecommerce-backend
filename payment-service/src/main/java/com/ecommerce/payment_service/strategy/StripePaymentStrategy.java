package com.ecommerce.payment_service.strategy;

import com.ecommerce.payment_service.dto.PaymentRequest;
import com.ecommerce.payment_service.dto.PaymentResponse;
import com.ecommerce.payment_service.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component("stripePaymentStrategy")
@RequiredArgsConstructor
public class StripePaymentStrategy implements PaymentStrategy {

    private final PaymentService paymentService;

    @Override
    public PaymentResponse createPayment(PaymentRequest request) throws Exception {
        // Gọi lại logic Stripe cũ đã làm
        return paymentService.createPaymentIntent(request);
    }

    @Override
    public void verifyWebhook(String payload, String signature) throws Exception {
        // Stripe webhook signature verification
    }
}
