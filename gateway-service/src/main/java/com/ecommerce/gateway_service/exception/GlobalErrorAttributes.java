package com.ecommerce.gateway_service.exception;

import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.web.reactive.error.DefaultErrorAttributes;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;

import java.util.HashMap;
import java.util.Map;

@Component
public class GlobalErrorAttributes extends DefaultErrorAttributes {

    @Override
    public Map<String, Object> getErrorAttributes(ServerRequest request, ErrorAttributeOptions options) {
        Map<String, Object> map = super.getErrorAttributes(request, options);
        
        Map<String, Object> errorFormat = new HashMap<>();
        errorFormat.put("success", false);
        errorFormat.put("error", map.getOrDefault("error", "INTERNAL_SERVER_ERROR"));
        errorFormat.put("message", map.get("message"));
        errorFormat.put("path", map.get("path"));
        
        return errorFormat;
    }
}
