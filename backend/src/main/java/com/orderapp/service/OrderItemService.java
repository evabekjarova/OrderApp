package com.orderapp.service;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.response.order.OrderResponses;

public interface OrderItemService {

    OrderResponses.Detail add(long orderId, OrderItemRequests.Save request);

    OrderResponses.Detail update(long orderId, long itemId, OrderItemRequests.Save request);

    OrderResponses.Detail remove(long orderId, long itemId, VersionRequest request);
}
