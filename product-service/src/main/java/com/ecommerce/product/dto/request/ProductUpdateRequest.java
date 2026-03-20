package com.ecommerce.product.dto.request;

import com.ecommerce.product.entity.ProductStatus;
import lombok.Data;
import java.math.BigDecimal;

@Data
public class ProductUpdateRequest {
    private String name;
    private String description;
    private BigDecimal price;
    private Integer stock;
    private String categoryId;
    private ProductStatus status;
}
