package com.orderapp.controller;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.service.OrderService;
import com.orderapp.service.OrderStatusService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orders;
    private final OrderStatusService statuses;
    private final QueryValidation validation;

    public OrderController(OrderService orders, OrderStatusService statuses, QueryValidation validation) {
        this.orders = orders;
        this.statuses = statuses;
        this.validation = validation;
    }

    @GetMapping
    public PageResponse<OrderResponses.Summary> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) OrderRequests.SortField sortBy,
            @RequestParam(required = false) PageOptions.Direction direction,
            @RequestParam(required = false) Integer pageNumber,
            @RequestParam(required = false) Integer pageSize) {
        return orders.search(validation.validate(new OrderRequests.Search(search, status, customerId, fromDate, toDate,
                sortBy, direction, new PageOptions(pageNumber, pageSize))));
    }

    @GetMapping("/{orderId}")
    public OrderResponses.Detail get(@PathVariable @Positive long orderId) {
        return orders.getById(orderId);
    }

    @PostMapping
    public ResponseEntity<OrderResponses.Detail> create(@Valid @RequestBody OrderRequests.Create request) {
        return created(orders.create(request));
    }

    @PutMapping("/{orderId}")
    public OrderResponses.Detail update(@PathVariable @Positive long orderId,
                                        @Valid @RequestBody OrderRequests.Update request) {
        return orders.update(orderId, request);
    }

    @DeleteMapping("/{orderId}")
    public ResponseEntity<Void> delete(@PathVariable @Positive long orderId,
                                       @RequestParam @PositiveOrZero long expectedVersion) {
        orders.delete(orderId, new VersionRequest(expectedVersion));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{orderId}/copy")
    public ResponseEntity<OrderResponses.Detail> copy(@PathVariable @Positive long orderId,
                                                      @Valid @RequestBody OrderRequests.Copy request) {
        return created(orders.copy(orderId, request));
    }

    @PostMapping("/{orderId}/status-transitions")
    public OrderResponses.Detail changeStatus(@PathVariable @Positive long orderId,
                                              @Valid @RequestBody OrderRequests.ChangeStatus request) {
        return statuses.changeStatus(orderId, request);
    }

    @GetMapping("/{orderId}/status-history")
    public List<OrderResponses.StatusHistoryEntry> getHistory(@PathVariable @Positive long orderId) {
        return statuses.getHistory(orderId);
    }

    private static ResponseEntity<OrderResponses.Detail> created(OrderResponses.Detail order) {
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }
}
