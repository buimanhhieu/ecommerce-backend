package com.ecommerce.product.dto.response;

import lombok.Builder;
import lombok.Data;
import java.math.BigDecimal;

@Data
@Builder
public class VariantResponse {
    private String id;
    private String name;
    private BigDecimal price;
    private Integer stock;
    private String sku;
}
