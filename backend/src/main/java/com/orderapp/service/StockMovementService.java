package com.orderapp.service;

import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.inventory.StockMovementResponse;

public interface StockMovementService {

    PageResponse<StockMovementResponse> getProductHistory(long productId, StockMovementSearch request);

    PageResponse<StockMovementResponse> getOrderHistory(long orderId, StockMovementSearch request);
}
