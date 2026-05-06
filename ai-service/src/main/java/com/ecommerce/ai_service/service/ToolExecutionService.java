package com.ecommerce.ai_service.service;

import com.ecommerce.ai_service.client.CartServiceClient;
import com.ecommerce.ai_service.client.OrderServiceClient;
import com.ecommerce.ai_service.client.ProductServiceClient;
import com.ecommerce.ai_service.dto.gemini.GeminiFunctionDeclaration;
import com.ecommerce.ai_service.dto.tool.ToolResult;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ToolExecutionService {

    private final OrderServiceClient orderClient;
    private final ProductServiceClient productClient;
    private final CartServiceClient cartClient;

    public List<GeminiFunctionDeclaration> getToolsForRole(String role) {
        return "SELLER".equalsIgnoreCase(role) ? sellerTools() : userTools();
    }

    public ToolResult execute(String toolName, Map<String, Object> args, String userId, String role) {
        log.info("[AI_CHAT] Executing tool: {} userId={} role={}", toolName, userId, role);
        try {
            return switch (toolName) {
                // Shared
                case "search_products" -> ToolResult.ok(productClient.searchProducts(
                        getString(args, "keyword", ""),
                        getString(args, "categoryId", null),
                        getDouble(args, "minPrice"),
                        getDouble(args, "maxPrice")));
                case "get_product_detail" -> ToolResult.ok(productClient.getProductDetail(
                        getString(args, "productId", "")));
                // USER tools
                case "get_my_orders"    -> ToolResult.ok(orderClient.getMyOrders(userId));
                case "get_order_detail" -> ToolResult.ok(orderClient.getOrderDetail(
                        getString(args, "orderId", ""), userId));
                case "get_cart"         -> ToolResult.ok(cartClient.getCart(userId));
                // SELLER tools
                case "get_seller_stats"         -> ToolResult.ok(orderClient.getSellerStats(userId));
                case "get_seller_revenue"       -> ToolResult.ok(orderClient.getSellerRevenue(
                        userId, getString(args, "range", "day")));
                case "get_seller_orders"        -> ToolResult.ok(orderClient.getSellerOrders(userId));
                case "get_seller_top_products"  -> ToolResult.ok(orderClient.getSellerTopProducts(userId));
                default -> ToolResult.error("Tool không tồn tại: " + toolName);
            };
        } catch (Exception e) {
            log.error("[AI_CHAT] Tool {} failed: {}", toolName, e.getMessage());
            return ToolResult.error("Tool " + toolName + " gặp lỗi, thử lại sau.");
        }
    }

    private List<GeminiFunctionDeclaration> userTools() {
        return List.of(
                tool("search_products", "Tìm kiếm sản phẩm theo từ khóa. Dùng khi user muốn tìm mua gì đó.",
                        Map.of("type", "object",
                                "properties", Map.of(
                                        "keyword", Map.of("type", "string", "description", "Từ khóa tìm kiếm"),
                                        "minPrice", Map.of("type", "number", "description", "Giá tối thiểu"),
                                        "maxPrice", Map.of("type", "number", "description", "Giá tối đa")),
                                "required", List.of("keyword"))),
                tool("get_product_detail", "Lấy chi tiết một sản phẩm theo ID.",
                        Map.of("type", "object",
                                "properties", Map.of("productId", Map.of("type", "string")),
                                "required", List.of("productId"))),
                tool("get_my_orders", "Lấy danh sách đơn hàng gần nhất của user. Dùng khi user hỏi 'đơn của tôi', 'đơn hàng đang ở đâu'.",
                        emptySchema()),
                tool("get_order_detail", "Lấy chi tiết một đơn hàng cụ thể.",
                        Map.of("type", "object",
                                "properties", Map.of("orderId", Map.of("type", "string", "description", "ID đơn hàng")),
                                "required", List.of("orderId"))),
                tool("get_cart", "Xem giỏ hàng hiện tại của user.",
                        emptySchema())
        );
    }

    private List<GeminiFunctionDeclaration> sellerTools() {
        return List.of(
                tool("get_seller_stats", "Lấy thống kê tổng quan shop: tổng đơn, doanh thu, đơn mới hôm nay.",
                        emptySchema()),
                tool("get_seller_revenue", "Lấy biểu đồ doanh thu theo ngày hoặc tháng.",
                        Map.of("type", "object",
                                "properties", Map.of("range", Map.of("type", "string", "description", "day hoặc month")),
                                "required", List.of())),
                tool("get_seller_orders", "Lấy danh sách đơn hàng của shop cần xử lý.",
                        emptySchema()),
                tool("get_seller_top_products", "Lấy top 5 sản phẩm bán chạy nhất của shop.",
                        emptySchema()),
                tool("search_products", "Tìm kiếm sản phẩm theo từ khóa.",
                        Map.of("type", "object",
                                "properties", Map.of("keyword", Map.of("type", "string")),
                                "required", List.of("keyword")))
        );
    }

    private GeminiFunctionDeclaration tool(String name, String description, Map<String, Object> parameters) {
        return GeminiFunctionDeclaration.builder()
                .name(name).description(description).parameters(parameters).build();
    }

    private Map<String, Object> emptySchema() {
        return Map.of("type", "object", "properties", Map.of(), "required", List.of());
    }

    private String getString(Map<String, Object> args, String key, String defaultVal) {
        Object v = args != null ? args.get(key) : null;
        return v != null ? v.toString() : defaultVal;
    }

    private Double getDouble(Map<String, Object> args, String key) {
        Object v = args != null ? args.get(key) : null;
        if (v instanceof Number n) return n.doubleValue();
        return null;
    }
}
