package com.ecommerce.order_service.repository;

import com.ecommerce.order_service.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

import java.util.List;

public interface OrderRepository extends JpaRepository<Order, String> {
    List<Order> findByUserId(String userId);

    @Query("SELECT DISTINCT o FROM Order o JOIN o.items i WHERE i.sellerId = :sellerId ORDER BY o.createdAt DESC")
    List<Order> findBySellerId(@Param("sellerId") String sellerId);

    @Query("SELECT DISTINCT o FROM Order o JOIN o.items i WHERE i.sellerId = :sellerId AND o.createdAt >= :since")
    List<Order> findBySellerIdSince(@Param("sellerId") String sellerId, @Param("since") LocalDateTime since);

    // Revenue by day: returns [date_label, revenue, order_count]
    @Query(value = """
        SELECT TO_CHAR(o.created_at, 'DD/MM') AS label,
               COALESCE(SUM(oi.subtotal), 0) AS revenue,
               COUNT(DISTINCT o.id) AS orders
        FROM orders o
        JOIN order_items oi ON o.id = oi.order_id
        WHERE oi.seller_id = :sellerId
          AND o.created_at >= :since
          AND o.status NOT IN ('CANCELLED')
        GROUP BY TO_CHAR(o.created_at, 'DD/MM'), DATE(o.created_at)
        ORDER BY DATE(o.created_at)
        """, nativeQuery = true)
    List<Object[]> revenueByDay(@Param("sellerId") String sellerId, @Param("since") LocalDateTime since);

    // Revenue by month: returns [month_label, revenue, order_count]
    @Query(value = """
        SELECT TO_CHAR(o.created_at, 'MM/YYYY') AS label,
               COALESCE(SUM(oi.subtotal), 0) AS revenue,
               COUNT(DISTINCT o.id) AS orders
        FROM orders o
        JOIN order_items oi ON o.id = oi.order_id
        WHERE oi.seller_id = :sellerId
          AND o.status NOT IN ('CANCELLED')
        GROUP BY TO_CHAR(o.created_at, 'MM/YYYY'), DATE_TRUNC('month', o.created_at)
        ORDER BY DATE_TRUNC('month', o.created_at)
        """, nativeQuery = true)
    List<Object[]> revenueByMonth(@Param("sellerId") String sellerId);

    // Top products: returns [productId, productName, productImage, totalSold, totalRevenue]
    @Query(value = """
        SELECT oi.product_id,
               oi.product_name,
               oi.product_image,
               SUM(oi.quantity) AS total_sold,
               SUM(oi.subtotal) AS total_revenue
        FROM order_items oi
        JOIN orders o ON o.id = oi.order_id
        WHERE oi.seller_id = :sellerId
          AND o.status NOT IN ('CANCELLED')
        GROUP BY oi.product_id, oi.product_name, oi.product_image
        ORDER BY total_revenue DESC
        LIMIT :limit
        """, nativeQuery = true)
    List<Object[]> topProducts(@Param("sellerId") String sellerId, @Param("limit") int limit);
}