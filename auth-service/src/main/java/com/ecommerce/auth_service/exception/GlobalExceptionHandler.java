package com.ecommerce.auth_service.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, Object>> handleRuntimeException(RuntimeException ex) {
        Map<String, Object> errorFormat = new HashMap<>();
        errorFormat.put("success", false);
        
        HttpStatus status = HttpStatus.BAD_REQUEST;
        
        if ("USER_NOT_FOUND".equals(ex.getMessage())) {
            status = HttpStatus.NOT_FOUND;
        } else if ("INVALID_PASSWORD".equals(ex.getMessage()) || "TOKEN_EXPIRED".equals(ex.getMessage())
                || "INVALID_TOKEN".equals(ex.getMessage()) || "TOKEN_REVOKED".equals(ex.getMessage())) {
            status = HttpStatus.UNAUTHORIZED;
        } else if ("EMAIL_ALREADY_EXISTS".equals(ex.getMessage())) {
            status = HttpStatus.CONFLICT;
        } else if ("EMAIL_NOT_VERIFIED".equals(ex.getMessage())) {
            status = HttpStatus.FORBIDDEN;
        } else if ("OTP_EXPIRED".equals(ex.getMessage()) || "INVALID_OTP".equals(ex.getMessage())
                || "INVALID_VERIFICATION_CODE".equals(ex.getMessage())) {
            status = HttpStatus.BAD_REQUEST;
        }
        
        errorFormat.put("error", ex.getMessage());
        return ResponseEntity.status(status).body(errorFormat);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, Object> errorFormat = new HashMap<>();
        errorFormat.put("success", false);
        
        StringBuilder errors = new StringBuilder();
        ex.getBindingResult().getAllErrors().forEach((error) -> {
            String errorMessage = error.getDefaultMessage();
            errors.append(errorMessage).append(". ");
        });
        
        errorFormat.put("error", errors.toString().trim());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errorFormat);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<Map<String, Object>> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex) {
        Map<String, Object> errorFormat = new HashMap<>();
        errorFormat.put("success", false);
        errorFormat.put("error", "METHOD_NOT_ALLOWED");
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(errorFormat);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleAllExceptions(Exception ex) {
        log.error("Internal server error", ex);
        Map<String, Object> errorFormat = new HashMap<>();
        errorFormat.put("success", false);
        errorFormat.put("error", "INTERNAL_SERVER_ERROR");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorFormat);
    }
}
