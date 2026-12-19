package com.orderapp.repository.projection;

import com.orderapp.model.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;

public interface OrderSummary {

    Long getId();

    String getOrderNumber();

    LocalDate getOrderDate();

    String getCustomerName();

    OrderStatus getStatus();

    long getItemCount();

    BigDecimal getTotalAmount();

    long getVersion();
}
