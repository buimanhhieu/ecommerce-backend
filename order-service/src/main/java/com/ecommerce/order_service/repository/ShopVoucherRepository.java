package com.ecommerce.order_service.repository;

import com.ecommerce.order_service.entity.ShopVoucher;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ShopVoucherRepository extends JpaRepository<ShopVoucher, String> {

    List<ShopVoucher> findBySellerIdOrderByCreatedAtDesc(String sellerId);

    @Query("SELECT v FROM ShopVoucher v WHERE v.sellerId = :sellerId AND v.active = true " +
           "AND (v.expiresAt IS NULL OR v.expiresAt > :now) " +
           "AND (v.usageLimit IS NULL OR v.usedCount < v.usageLimit) " +
           "ORDER BY v.createdAt DESC")
    List<ShopVoucher> findActiveBySellerId(@Param("sellerId") String sellerId,
                                           @Param("now") LocalDateTime now);
}
