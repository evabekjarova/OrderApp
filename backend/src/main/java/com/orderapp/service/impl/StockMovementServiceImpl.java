package com.orderapp.service.impl;

import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.inventory.StockMovementResponse;
import com.orderapp.mapper.HistoryMapper;
import com.orderapp.mapper.PageMapper;
import com.orderapp.repository.StockMovementRepository;
import com.orderapp.service.StockMovementService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class StockMovementServiceImpl implements StockMovementService {

    private final StockMovementRepository stockMovements;
    private final Validator validator;

    public StockMovementServiceImpl(StockMovementRepository stockMovements, Validator validator) {
        this.stockMovements = stockMovements;
        this.validator = validator;
    }

    @Override
    public PageResponse<StockMovementResponse> getProductHistory(long productId, StockMovementSearch request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        var page = stockMovements.findProductHistory(productId, request.movementType(), request.fromTime(),
                request.toTime(), pageable);
        return PageMapper.toResponse(page, HistoryMapper::toStockMovement);
    }

    @Override
    public PageResponse<StockMovementResponse> getOrderHistory(long orderId, StockMovementSearch request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        var page = stockMovements.findOrderHistory(orderId, request.movementType(), request.fromTime(), request.toTime(),
                pageable);
        return PageMapper.toResponse(page, HistoryMapper::toStockMovement);
    }
}
