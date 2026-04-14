package com.ecommerce.order_service.service.impl;

import com.ecommerce.order_service.dto.request.OrderRequest;
import com.ecommerce.order_service.dto.response.OrderResponse;
import com.ecommerce.order_service.dto.response.OrderItemResponse;
import com.ecommerce.order_service.dto.response.ShippingAddressResponse;
import com.ecommerce.order_service.entity.Order;
import com.ecommerce.order_service.entity.OrderItem;
import com.ecommerce.order_service.entity.ShippingAddress;
import com.ecommerce.order_service.exception.CustomException;
import com.ecommerce.order_service.kafka.event.OrderCreatedEvent;
import com.ecommerce.order_service.kafka.producer.OrderEventProducer;
import com.ecommerce.order_service.repository.OrderRepository;
import com.ecommerce.order_service.repository.OrderItemRepository;
import com.ecommerce.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class OrderServiceImpl implements OrderService {

    private final OrderRepository repository;
    private final OrderItemRepository orderItemRepository;
    private final OrderEventProducer orderEventProducer;
    private final RestTemplate restTemplate;

    @Value("${services.cart-url}")
    private String cartServiceUrl;

    @Value("${services.product-url}")
    private String productServiceUrl;

    @Override
    @Transactional
    public OrderResponse create(OrderRequest request, String userId) {
        // Build ShippingAddress from request
        ShippingAddress shippingAddress = ShippingAddress.builder()
                .fullName(request.getShippingAddress().getFullName())
                .phoneNumber(request.getShippingAddress().getPhoneNumber())
                .street(request.getShippingAddress().getStreet())
                .ward(request.getShippingAddress().getWard())
                .district(request.getShippingAddress().getDistrict())
                .province(request.getShippingAddress().getProvince())
                .postalCode(request.getShippingAddress().getPostalCode())
                .build();

        // Create Order — userId lấy từ JWT header, không phải từ request body
        Order order = Order.builder()
                .userId(userId)
                .totalPrice(request.getTotalPrice())
                .status("PENDING")
                .shippingAddress(shippingAddress)
                .build();

        Order savedOrder = repository.save(order);

        // Create OrderItems
        if (request.getItems() != null && !request.getItems().isEmpty()) {
            request.getItems().forEach(itemRequest -> {
                OrderItem item = OrderItem.builder()
                        .order(savedOrder)
                        .productId(itemRequest.getProductId())
                        .productName(itemRequest.getProductName())
                        .productImage(itemRequest.getProductImage())
                        .quantity(itemRequest.getQuantity())
                        .price(itemRequest.getPrice())
                        .variantId(itemRequest.getVariantId())
                        .sellerId(itemRequest.getSellerId())
                        .build();
                orderItemRepository.save(item);
            });
        }

        // Publish Kafka event để notification-service gửi thông báo cho user
        try {
            orderEventProducer.sendOrderCreatedEvent(OrderCreatedEvent.builder()
                    .orderId(savedOrder.getId())
                    .userId(userId)
                    .totalPrice(savedOrder.getTotalPrice())
                    .build());
        } catch (Exception e) {
            log.error("Failed to publish order_created event for orderId: {}", savedOrder.getId(), e);
        }

        // Trừ stock cho từng item trong đơn hàng
        if (request.getItems() != null) {
            for (var itemRequest : request.getItems()) {
                try {
                    String url = productServiceUrl + "/products/" + itemRequest.getProductId()
                            + "/decrement-stock?quantity=" + itemRequest.getQuantity()
                            + (itemRequest.getVariantId() != null ? "&variantId=" + itemRequest.getVariantId() : "");
                    restTemplate.postForEntity(url, null, Void.class);
                } catch (Exception e) {
                    log.error("Failed to decrement stock for product: {}, variant: {}",
                            itemRequest.getProductId(), itemRequest.getVariantId(), e);
                }
            }
        }

        // Xóa giỏ hàng sau khi đặt hàng thành công
        try {
            org.springframework.http.HttpHeaders cartHeaders = new org.springframework.http.HttpHeaders();
            cartHeaders.set("X-User-Id", userId);
            restTemplate.exchange(
                    cartServiceUrl + "/cart",
                    org.springframework.http.HttpMethod.DELETE,
                    new org.springframework.http.HttpEntity<>(null, cartHeaders),
                    Void.class
            );
            log.info("Cart cleared for userId: {} after order: {}", userId, savedOrder.getId());
        } catch (Exception e) {
            log.warn("Could not clear cart for userId: {} after order creation: {}", userId, e.getMessage());
        }

        return mapToResponse(savedOrder);
    }

    @Override
    public List<OrderResponse> getAll() {
        return repository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<OrderResponse> getMyOrders(String userId) {
        return repository.findByUserId(userId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public List<OrderResponse> getSellerOrders(String sellerId) {
        return repository.findBySellerId(sellerId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional
    public OrderResponse getById(String id) {
        Order order = repository.findById(id)
                .orElseThrow(() -> new CustomException("Order not found", HttpStatus.NOT_FOUND));

        return mapToResponse(order);
    }

    @Override
    @Transactional
    public OrderResponse update(String id, OrderRequest request) {
        Order order = repository.findById(id)
                .orElseThrow(() -> new CustomException("Order not found", HttpStatus.NOT_FOUND));

        order.setTotalPrice(request.getTotalPrice());

        // Update ShippingAddress
        if (request.getShippingAddress() != null) {
            ShippingAddress address = ShippingAddress.builder()
                    .fullName(request.getShippingAddress().getFullName())
                    .phoneNumber(request.getShippingAddress().getPhoneNumber())
                    .street(request.getShippingAddress().getStreet())
                    .ward(request.getShippingAddress().getWard())
                    .district(request.getShippingAddress().getDistrict())
                    .province(request.getShippingAddress().getProvince())
                    .postalCode(request.getShippingAddress().getPostalCode())
                    .build();
            order.setShippingAddress(address);
        }

        return mapToResponse(repository.save(order));
    }

    @Override
    @Transactional
    public void delete(String id) {
        if (!repository.existsById(id)) {
            throw new CustomException("Order not found", HttpStatus.NOT_FOUND);
        }
        repository.deleteById(id);
    }

    @Override
    @Transactional
    public OrderResponse updateStatus(String id, String status) {
        Order order = repository.findById(id)
                .orElseThrow(() -> new CustomException("Order not found", HttpStatus.NOT_FOUND));

        List<String> validStatuses = List.of("PENDING", "CONFIRMED", "SHIPPING", "DELIVERED", "CANCELLED");
        if (!validStatuses.contains(status)) {
            throw new CustomException("Invalid order status: " + status, HttpStatus.BAD_REQUEST);
        }

        order.setStatus(status);
        return mapToResponse(repository.save(order));
    }

    private OrderResponse mapToResponse(Order order) {
        List<OrderItemResponse> itemsResponse = order.getItems() != null ?
                order.getItems().stream()
                        .map(item -> OrderItemResponse.builder()
                                .id(item.getId())
                                .productId(item.getProductId())
                                .productName(item.getProductName())
                                .productImage(item.getProductImage())
                                .quantity(item.getQuantity())
                                .price(item.getPrice())
                                .variantId(item.getVariantId())
                                .subtotal(item.getSubtotal())
                                .build())
                        .toList()
                : List.of();

        ShippingAddressResponse addressResponse = null;
        if (order.getShippingAddress() != null) {
            addressResponse = ShippingAddressResponse.builder()
                    .fullName(order.getShippingAddress().getFullName())
                    .phoneNumber(order.getShippingAddress().getPhoneNumber())
                    .street(order.getShippingAddress().getStreet())
                    .ward(order.getShippingAddress().getWard())
                    .district(order.getShippingAddress().getDistrict())
                    .province(order.getShippingAddress().getProvince())
                    .postalCode(order.getShippingAddress().getPostalCode())
                    .fullAddress(order.getShippingAddress().getFullAddress())
                    .build();
        }

        return OrderResponse.builder()
                .id(order.getId())
                .userId(order.getUserId())
                .totalPrice(order.getTotalPrice())
                .status(order.getStatus())
                .shippingAddress(addressResponse)
                .items(itemsResponse)
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .build();
    }
}