package com.orderapp.service;

import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.response.order.OrderResponses;

import java.util.List;

public interface OrderStatusService {

    OrderResponses.Detail changeStatus(long orderId, OrderRequests.ChangeStatus request);

    List<OrderResponses.StatusHistoryEntry> getHistory(long orderId);
}
