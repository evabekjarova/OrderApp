package com.orderapp.repository.projection;

import java.math.BigDecimal;

public interface ProductSelection {

    Long getId();

    String getProductNumber();

    String getName();

    BigDecimal getUnitPrice();

    long getStockQuantity();
}
