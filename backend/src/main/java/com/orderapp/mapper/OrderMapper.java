package com.orderapp.mapper;

import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.repository.projection.OrderHeader;
import com.orderapp.repository.projection.OrderItemDetail;
import com.orderapp.repository.projection.OrderSummary;

import java.time.LocalDateTime;
import java.util.List;

public final class OrderMapper {

    private OrderMapper() {
    }

    public static OrderResponses.Summary toSummary(OrderSummary order) {
        return new OrderResponses.Summary(order.getId(), order.getOrderNumber(), order.getOrderDate(),
                order.getCustomerName(), order.getStatus(), order.getItemCount(), order.getTotalAmount(),
                order.getVersion());
    }

    public static OrderResponses.Detail toDetail(OrderHeader order, List<OrderItemDetail> items,
                                                  LocalDateTime createdAt, LocalDateTime updatedAt) {
        return new OrderResponses.Detail(order.getId(), order.getOrderNumber(), order.getOrderDate(),
                order.getCustomerId(), order.getCustomerName(), order.getCustomerEmail(),
                order.getCustomerBillingAddress(), order.getStatus(), order.getNote(), order.getCurrencyCode(),
                order.getConfirmedAt(), createdAt, updatedAt, items.stream().map(OrderMapper::toItem).toList(),
                order.getTotalAmount(), order.getVersion());
    }

    public static OrderResponses.Item toItem(OrderItemDetail item) {
        return new OrderResponses.Item(item.getId(), item.getProductId(), item.getProductName(), item.getQuantity(),
                item.getUnitPrice(), item.getLineTotal());
    }
}
