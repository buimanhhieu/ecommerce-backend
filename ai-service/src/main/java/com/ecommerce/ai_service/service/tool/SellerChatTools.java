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

    private String userId(ToolContext ctx) {
        return ctx.getContext().get("userId").toString();
    }
}
