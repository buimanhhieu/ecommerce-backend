package com.ecommerce.order_service.service;

import com.ecommerce.order_service.dto.request.OrderRequest;
import com.ecommerce.order_service.dto.response.*;

import java.util.List;

public interface OrderService {

    OrderResponse create(OrderRequest request, String userId);

    List<OrderResponse> getAll();

    List<OrderResponse> getMyOrders(String userId);

    List<OrderResponse> getSellerOrders(String sellerId);

    OrderResponse getById(String id);

    OrderResponse update(String id, OrderRequest request);

    void delete(String id);

    OrderResponse updateStatus(String id, String status);

    SellerStatsResponse getSellerStats(String sellerId);

    List<RevenueDataPointResponse> getSellerRevenue(String sellerId, String range);

    List<TopProductResponse> getTopProducts(String sellerId, int limit);
}