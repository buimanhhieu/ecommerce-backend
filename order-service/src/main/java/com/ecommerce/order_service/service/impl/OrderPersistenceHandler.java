package com.ecommerce.order_service.service.impl;

import com.ecommerce.order_service.component.OrderEventPublisher;
import com.ecommerce.order_service.dto.request.OrderItemRequest;
import com.ecommerce.order_service.dto.request.OrderRequest;
import com.ecommerce.order_service.entity.Order;
import com.ecommerce.order_service.entity.OrderItem;
import com.ecommerce.order_service.entity.ShippingAddress;
import com.ecommerce.order_service.repository.OrderItemRepository;
import com.ecommerce.order_service.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


@Service
@RequiredArgsConstructor
class OrderPersistenceHandler {

    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderEventPublisher orderEventPublisher;

    @Transactional
    public Order persist(OrderRequest request, String userId, double totalPrice, ShippingAddress address,
                         String voucherId, Double discountAmount) {
        String paymentMethod = request.getPaymentMethod() != null ? request.getPaymentMethod().toUpperCase() : "COD";
        String paymentStatus = "STRIPE".equals(paymentMethod) ? "PENDING" : "PENDING"; // Both pending initially

        Order order = orderRepository.save(Order.builder()
                .userId(userId)
                .totalPrice(totalPrice)
                .shippingFee(request.getShippingFee())
                .discount(request.getDiscount())
                .status("PENDING")
                .paymentMethod(paymentMethod)
                .paymentStatus(paymentStatus)
                .voucherId(voucherId)
                .discountAmount(discountAmount)
                .shippingAddress(address)
                .build());

        List<OrderItemRequest> items = request.getItems();
        if (items != null && !items.isEmpty()) {
            List<OrderItem> entities = items.stream()
                    .map(itemReq -> OrderItem.builder()
                            .order(order)
                            .productId(itemReq.getProductId())
                            .productName(itemReq.getProductName())
                            .productImage(itemReq.getProductImage())
                            .quantity(itemReq.getQuantity())
                            .price(itemReq.getPrice())
                            .variantId(itemReq.getVariantId())
                            .sellerId(itemReq.getSellerId())
                            .build())
                    .toList();
            orderItemRepository.saveAll(entities);
        }

        // Save outbox event in the same transaction — Kafka publish happens after commit
        orderEventPublisher.scheduleOrderCreated(order.getId(), userId, totalPrice);

        return order;
    }
}
