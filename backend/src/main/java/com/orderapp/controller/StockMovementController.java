package com.orderapp.controller;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.inventory.StockMovementResponse;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.service.StockMovementService;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.TimeZone;

@RestController
@RequestMapping("/api/stock-movements")
public class StockMovementController {

    private final StockMovementService movements;
    private final QueryValidation validation;

    public StockMovementController(StockMovementService movements, QueryValidation validation) {
        this.movements = movements;
        this.validation = validation;
    }

    @GetMapping
    public PageResponse<StockMovementResponse> search(
            @RequestParam(required = false) Long productId,
            @RequestParam(required = false) Long orderId,
            @RequestParam(required = false) StockMovementType movementType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime fromTime,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime toTime,
            @RequestParam(defaultValue = "UTC") TimeZone timeZone,
            @RequestParam(required = false) StockMovementSearch.SortField sortBy,
            @RequestParam(required = false) PageOptions.Direction direction,
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        validation.validate(new HistoryScope(productId, orderId));
        var request = validation.validate(new StockMovementSearch(movementType, fromTime, toTime, sortBy, direction,
                new PageOptions(pageNumber, pageSize), timeZone.toZoneId()));
        return productId == null ? movements.getOrderHistory(orderId, request)
                : movements.getProductHistory(productId, request);
    }

    private record HistoryScope(@Positive Long productId, @Positive Long orderId) {

        @AssertTrue(message = "Specify exactly one of productId or orderId")
        public boolean isScopeValid() {
            return (productId == null) != (orderId == null);
        }
    }
}
