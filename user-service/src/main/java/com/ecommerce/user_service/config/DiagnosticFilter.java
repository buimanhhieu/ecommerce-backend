package com.ecommerce.user_service.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
public class DiagnosticFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        
        String path = request.getRequestURI();
        String contentType = request.getContentType();
        
        System.out.println("DIAGNOSTIC: " + request.getMethod() + " " + path);
        System.out.println("DIAGNOSTIC: Content-Type: " + contentType);
        
        if (contentType != null && contentType.contains("multipart")) {
            System.out.println("DIAGNOSTIC: Multipart detected!");
        }

        filterChain.doFilter(request, response);
    }
}
