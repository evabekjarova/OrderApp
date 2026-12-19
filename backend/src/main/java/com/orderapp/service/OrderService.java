package com.orderapp.service;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.order.OrderResponses;

public interface OrderService {

    OrderResponses.Detail create(OrderRequests.Create request);

    PageResponse<OrderResponses.Summary> search(OrderRequests.Search request);

    OrderResponses.Detail getById(long orderId);

    OrderResponses.Detail update(long orderId, OrderRequests.Update request);

    void delete(long orderId, VersionRequest request);

    OrderResponses.Detail copy(long sourceOrderId, OrderRequests.Copy request);
}
