package com.ecommerce.order_service.service.impl;

import com.ecommerce.order_service.dto.request.OrderRequest;
import com.ecommerce.order_service.dto.response.*;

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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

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

    /** Kiểm tra tồn kho trước khi tạo đơn; ném CustomException 400 nếu thiếu hàng */
    private void validateStock(OrderRequest request) {
        if (request.getItems() == null || request.getItems().isEmpty()) return;

        // Build payload for product-service /products/check-stock
        List<Map<String, Object>> items = new ArrayList<>();
        for (var item : request.getItems()) {
            Map<String, Object> entry = new java.util.HashMap<>();
            entry.put("productId", item.getProductId());
            entry.put("variantId", item.getVariantId());
            entry.put("quantity", item.getQuantity());
            items.add(entry);
        }
        Map<String, Object> body = Map.of("items", items);

        try {
            var response = restTemplate.postForEntity(
                    productServiceUrl + "/products/check-stock",
                    body,
                    Map.class
            );
            if (response.getBody() != null) {
                Object availableObj = response.getBody().get("available");
                boolean available = Boolean.TRUE.equals(availableObj);
                if (!available) {
                    Object outList = response.getBody().get("outOfStockItems");
                    StringBuilder msg = new StringBuilder("Một số sản phẩm không đủ tồn kho:");
                    if (outList instanceof List<?> list) {
                        for (Object o : list) {
                            if (o instanceof Map<?, ?> m) {
                                msg.append(" [").append(m.get("productName"))
                                   .append(" — yêu cầu ").append(m.get("requested"))
                                   .append(", còn ").append(m.get("available")).append("]");
                            }
                        }
                    }
                    throw new CustomException(msg.toString(), HttpStatus.BAD_REQUEST);
                }
            }
        } catch (CustomException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Stock check failed (skipping): {}", e.getMessage());
            // Nếu product-service không khả dụng, vẫn cho phép tạo đơn (graceful degradation)
        }
    }

    @Override
    @Transactional
    public OrderResponse create(OrderRequest request, String userId) {
        // Kiểm tra tồn kho trước khi tạo đơn
        validateStock(request);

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

        // Tính totalPrice từ items, không tin tưởng giá trị từ client
        double totalPrice = request.getItems().stream()
                .mapToDouble(item -> item.getPrice() * item.getQuantity())
                .sum();

        // Create Order — userId lấy từ JWT header, không phải từ request body
        Order order = Order.builder()
                .userId(userId)
                .totalPrice(totalPrice)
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

        // Trừ stock cho từng item trong đơn hàng (TRƯỚC khi publish Kafka để tránh event khi rollback)
        if (request.getItems() != null) {
            boolean stockFailed = false;
            String stockFailReason = null;

            for (var itemRequest : request.getItems()) {
                try {
                    String url = productServiceUrl + "/products/" + itemRequest.getProductId()
                            + "/decrement-stock?quantity=" + itemRequest.getQuantity()
                            + (itemRequest.getVariantId() != null ? "&variantId=" + itemRequest.getVariantId() : "");
                    restTemplate.postForEntity(url, null, Void.class);
                } catch (Exception e) {
                    log.error("Failed to decrement stock for product: {}, variant: {}",
                            itemRequest.getProductId(), itemRequest.getVariantId(), e);
                    stockFailed = true;
                    stockFailReason = "Không thể trừ tồn kho cho sản phẩm: " + itemRequest.getProductName();
                    break;
                }
            }

            if (stockFailed) {
                // Ném exception → @Transactional tự rollback toàn bộ order + items
                log.warn("Stock decrement failed, rolling back order creation: {}", stockFailReason);
                throw new CustomException(
                        stockFailReason != null ? stockFailReason : "Không thể xử lý tồn kho",
                        HttpStatus.CONFLICT
                );
            }
        }

        // Publish Kafka event SAU KHI trừ stock thành công
        try {
            orderEventProducer.sendOrderCreatedEvent(OrderCreatedEvent.builder()
                    .orderId(savedOrder.getId())
                    .userId(userId)
                    .totalPrice(savedOrder.getTotalPrice())
                    .build());
        } catch (Exception e) {
            log.error("Failed to publish order_created event for orderId: {}", savedOrder.getId(), e);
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

    @Override
    public SellerStatsResponse getSellerStats(String sellerId) {
        List<Order> orders = repository.findBySellerId(sellerId);
        long total = orders.size();
        double revenue = orders.stream()
                .filter(o -> !"CANCELLED".equals(o.getStatus()))
                .mapToDouble(o -> o.getTotalPrice() != null ? o.getTotalPrice() : 0)
                .sum();
        LocalDateTime startOfDay = LocalDateTime.now().toLocalDate().atStartOfDay();
        long newToday = orders.stream()
                .filter(o -> o.getCreatedAt() != null && o.getCreatedAt().isAfter(startOfDay))
                .count();
        // Lấy số sản phẩm ACTIVE từ product-service
        long activeProducts = 0;
        try {
            String url = productServiceUrl + "/products?sellerId=" + sellerId + "&size=1";
            @SuppressWarnings("unchecked")
            Map<String, Object> resp = restTemplate.getForObject(url, Map.class);
            if (resp != null && resp.get("totalElements") instanceof Number n) {
                activeProducts = n.longValue();
            }
        } catch (Exception e) {
            log.warn("Could not fetch activeProducts from product-service: {}", e.getMessage());
        }
        return SellerStatsResponse.builder()
                .totalOrders(total)
                .totalRevenue(revenue)
                .activeProducts(activeProducts)
                .newOrdersToday(newToday)
                .build();
    }

    @Override
    public List<RevenueDataPointResponse> getSellerRevenue(String sellerId, String range) {
        List<Object[]> rows;
        if ("month".equals(range)) {
            rows = repository.revenueByMonth(sellerId);
        } else {
            LocalDateTime since = LocalDateTime.now().minusDays(30);
            rows = repository.revenueByDay(sellerId, since);
        }
        List<RevenueDataPointResponse> result = new ArrayList<>();
        for (Object[] row : rows) {
            String label = row[0] != null ? row[0].toString() : "";
            double revenue = row[1] instanceof Number ? ((Number) row[1]).doubleValue() : 0;
            long orderCount = row[2] instanceof Number ? ((Number) row[2]).longValue() : 0;
            result.add(RevenueDataPointResponse.builder()
                    .label(label).revenue(revenue).orders(orderCount).build());
        }
        return result;
    }

    @Override
    public List<TopProductResponse> getTopProducts(String sellerId, int limit) {
        List<Object[]> rows = repository.topProducts(sellerId, limit);
        List<TopProductResponse> result = new ArrayList<>();
        for (Object[] row : rows) {
            result.add(TopProductResponse.builder()
                    .productId(row[0] != null ? row[0].toString() : "")
                    .productName(row[1] != null ? row[1].toString() : "")
                    .productImage(row[2] != null ? row[2].toString() : null)
                    .totalSold(row[3] instanceof Number ? ((Number) row[3]).longValue() : 0)
                    .totalRevenue(row[4] instanceof Number ? ((Number) row[4]).doubleValue() : 0)
                    .build());
        }
        return result;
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