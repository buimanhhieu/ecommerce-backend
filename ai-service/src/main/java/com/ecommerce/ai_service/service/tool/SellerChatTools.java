package com.ecommerce.ai_service.service.tool;

import com.ecommerce.ai_service.client.OrderServiceClient;
import com.ecommerce.ai_service.client.ProductServiceClient;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class SellerChatTools {

    private final OrderServiceClient orderClient;
    private final ProductServiceClient productClient;

    @Tool(description = "Lấy thống kê tổng quan shop: tổng đơn, doanh thu, đơn mới hôm nay.")
    public Map<String, Object> getSellerStats(ToolContext ctx) {
        return orderClient.getSellerStats(userId(ctx));
    }

    @Tool(description = "Lấy doanh thu theo ngày hoặc tháng. range = 'day' hoặc 'month'.")
    public Map<String, Object> getSellerRevenue(
            @ToolParam(description = "Khoảng thời gian: 'day' hoặc 'month'") String range,
            ToolContext ctx) {
        return orderClient.getSellerRevenue(userId(ctx), range != null ? range : "day");
    }

    @Tool(description = "Lấy danh sách đơn hàng của shop cần xử lý.")
    public Map<String, Object> getSellerOrders(ToolContext ctx) {
        return orderClient.getSellerOrders(userId(ctx));
    }

    @Tool(description = "Lấy top 5 sản phẩm bán chạy nhất của shop.")
    public Map<String, Object> getSellerTopProducts(ToolContext ctx) {
        return orderClient.getSellerTopProducts(userId(ctx));
    }

    @Tool(description = "Tìm kiếm sản phẩm theo từ khóa.")
    public Map<String, Object> searchProducts(
            @ToolParam(description = "Từ khóa tìm kiếm", required = true) String keyword,
            ToolContext ctx) {
        return productClient.searchProducts(keyword, null, null, null);
    }

    @Tool(description = "Cập nhật trạng thái đơn hàng (ví dụ: chuyển sang đang giao).")
    public Map<String, Object> updateOrderStatus(
            @ToolParam(description = "Mã đơn hàng", required = true) String orderId,
            @ToolParam(description = "Trạng thái mới (CONFIRMED, SHIPPING, DELIVERED, CANCELLED)", required = true) String status,
            ToolContext ctx) {
        return orderClient.updateOrderStatus(orderId, status, userId(ctx));
    }

    @Tool(description = "Cập nhật giá bán của một sản phẩm.")
    public Map<String, Object> updateProductPrice(
            @ToolParam(description = "Mã sản phẩm", required = true) String productId,
            @ToolParam(description = "Giá mới", required = true) Double price,
            ToolContext ctx) {
        return productClient.updateProduct(productId, Map.of("price", price), userId(ctx));
    }

    @Tool(description = "Cập nhật số lượng tồn kho của một sản phẩm.")
    public Map<String, Object> updateProductStock(
            @ToolParam(description = "Mã sản phẩm", required = true) String productId,
            @ToolParam(description = "Số lượng tồn kho mới", required = true) Integer stock,
            ToolContext ctx) {
        return productClient.updateProduct(productId, Map.of("stock", stock), userId(ctx));
    }

    @Tool(description = "Đổi trạng thái của một sản phẩm (tạm ngưng bán hoặc mở bán lại).")
    public Map<String, Object> toggleProductStatus(
            @ToolParam(description = "Mã sản phẩm", required = true) String productId,
            @ToolParam(description = "Trạng thái mới: 'DISABLED' (Ngưng bán) hoặc 'ACTIVE' (Đang bán)", required = true) String status,
            ToolContext ctx) {
        if ("DISABLED".equalsIgnoreCase(status)) {
            return productClient.disableProduct(productId, userId(ctx));
        } else {
            return productClient.updateProduct(productId, Map.of("status", "ACTIVE"), userId(ctx));
        }
    }

    private String userId(ToolContext ctx) {
        return ctx.getContext().get("userId").toString();
    }
}
