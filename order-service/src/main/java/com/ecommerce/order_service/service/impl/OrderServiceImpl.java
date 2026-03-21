package com.ecommerce.order_service.service.impl;

import com.ecommerce.order_service.dto.request.OrderRequest;
import com.ecommerce.order_service.dto.response.OrderResponse;
import com.ecommerce.order_service.entity.Order;
import com.ecommerce.order_service.exception.CustomException;
import com.ecommerce.order_service.repository.OrderRepository;
import com.ecommerce.order_service.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository repository;

    @Override
    public OrderResponse create(OrderRequest request) {
        Order order = Order.builder()
                .userId(request.getUserId())
                .totalPrice(request.getTotalPrice())
                .status("CREATED")
                .build();

        return mapToResponse(repository.save(order));
    }

    @Override
    public List<OrderResponse> getAll() {
        return repository.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public OrderResponse getById(String id) {
        Order order = repository.findById(id)
                .orElseThrow(() -> new CustomException("Order not found", HttpStatus.NOT_FOUND));

        return mapToResponse(order);
    }

    @Override
    public OrderResponse update(String id, OrderRequest request) {
        Order order = repository.findById(id)
                .orElseThrow(() -> new CustomException("Order not found", HttpStatus.NOT_FOUND));

        order.setTotalPrice(request.getTotalPrice());

        return mapToResponse(repository.save(order));
    }

    @Override
    public void delete(String id) {
        if (!repository.existsById(id)) {
            throw new CustomException("Order not found", HttpStatus.NOT_FOUND);
        }
        repository.deleteById(id);
    }

    private OrderResponse mapToResponse(Order order) {
        return OrderResponse.builder()
                .id(order.getId())
                .userId(order.getUserId())
                .totalPrice(order.getTotalPrice())
                .status(order.getStatus())
                .build();
    }
}