package com.ecommerce.order_service.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.util.List;

@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderRequest {

    @NotBlank(message = "UserId không được để trống")
    private String userId;

    @Positive(message = "TotalPrice phải > 0")
    private Double totalPrice;

    @NotEmpty(message = "items không được để trống")
    @Valid
    private List<OrderItemRequest> items;

    @Valid
    @NotNull(message = "shippingAddress không được để trống")
    private ShippingAddressRequest shippingAddress;
}