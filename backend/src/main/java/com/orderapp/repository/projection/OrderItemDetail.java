package com.orderapp.repository.projection;

import java.math.BigDecimal;

public interface OrderItemDetail {

    Long getId();

    Long getProductId();

    String getProductName();

    int getQuantity();

    BigDecimal getUnitPrice();

    BigDecimal getLineTotal();
}
