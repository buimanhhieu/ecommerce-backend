package com.ecommerce.gateway_service.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class RoleAuthorizationFilter implements GlobalFilter, Ordered {

    private static final Logger logger = LoggerFactory.getLogger(RoleAuthorizationFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String method = request.getMethod().name();

        // Gateway Authentication Filter already injected the role if authenticated
        String role = request.getHeaders().getFirst("X-Role");

        // Example Rule: Only SELLER and ADMIN can create products
        if (path.startsWith("/api/products") && method.equals("POST")) {
            if (role == null || (!role.equals("SELLER") && !role.equals("ADMIN"))) {
                logger.warn("User with role {} is forbidden strictly from {}", role, path);
                throw new RuntimeException("FORBIDDEN");
            }
        }

        // Additional rules can be added here
        // e.g., if (path.startsWith("/api/admin") && !"ADMIN".equals(role)) ...

        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return 0; // Execute after JwtAuthenticationFilter (-1)
    }
}
