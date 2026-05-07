package com.ecommerce.gateway_service.filter;

import com.ecommerce.gateway_service.util.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class JwtAuthenticationFilter implements GlobalFilter, Ordered {

    @Autowired
    private JwtUtil jwtUtil;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String method = request.getMethod().name();

        // Public endpoints
        boolean isAuth = path.startsWith("/api/auth");
        boolean isPublicProduct = path.startsWith("/api/products") && method.equals("GET");
        boolean isWebsocket = path.startsWith("/socket.io") || path.startsWith("/ws");
        boolean isHealthCheck = path.equals("/api/ai/health");
        boolean isStripeWebhook = path.equals("/api/payments/webhook");

        if (isAuth || isPublicProduct || isWebsocket || isHealthCheck || isStripeWebhook) {
            return chain.filter(exchange);
        }

        String authHeader = request.getHeaders().getFirst("Authorization");

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            throw new RuntimeException("UNAUTHORIZED");
        }

        String token = authHeader.substring(7);

        if (!jwtUtil.validateToken(token)) {
            throw new RuntimeException("INVALID_TOKEN");
        }

        String userId = jwtUtil.extractUserId(token);
        String role = jwtUtil.extractRole(token);
        String email = jwtUtil.extractEmail(token);

        ServerHttpRequest.Builder mutatedBuilder = exchange.getRequest()
                .mutate()
                .header("X-User-Id", userId)
                .header("X-Role", role);
        if (email != null && !email.isBlank()) {
            mutatedBuilder.header("X-User-Email", email);
        }
        ServerHttpRequest mutatedRequest = mutatedBuilder.build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());
    }

    @Override
    public int getOrder() {
        return -1; // Execute before routing and authorization
    }
}
