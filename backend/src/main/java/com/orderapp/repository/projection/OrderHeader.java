package com.orderapp.repository.projection;

import com.orderapp.model.enums.OrderStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public interface OrderHeader {

    Long getId();

    String getOrderNumber();

    LocalDate getOrderDate();

    Long getCustomerId();

    String getCustomerName();

    String getCustomerEmail();

    String getCustomerBillingAddress();

    String getNote();

    String getCurrencyCode();

    OrderStatus getStatus();

    LocalDateTime getConfirmedAt();

    BigDecimal getTotalAmount();

    long getVersion();
}
