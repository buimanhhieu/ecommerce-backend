package com.ecommerce.order_service.dto.response;

import lombok.*;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderResponse {

    private String id;
    private String userId;
    private Double totalPrice;
    private String status;
}