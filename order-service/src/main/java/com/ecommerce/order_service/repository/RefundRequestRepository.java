package com.ecommerce.order_service.repository;

import com.ecommerce.order_service.entity.RefundRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RefundRequestRepository extends JpaRepository<RefundRequest, String> {
    Optional<RefundRequest> findByOrderId(String orderId);
    List<RefundRequest> findBySellerId(String sellerId);
    List<RefundRequest> findByBuyerId(String buyerId);
}
