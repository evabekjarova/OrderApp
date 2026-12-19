package com.orderapp.controller;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.service.OrderItemService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders/{orderId}/items")
public class OrderItemController {

    private final OrderItemService items;

    public OrderItemController(OrderItemService items) {
        this.items = items;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponses.Detail add(@PathVariable @Positive long orderId,
                                     @Valid @RequestBody OrderItemRequests.Save request) {
        return items.add(orderId, request);
    }

    @PutMapping("/{itemId}")
    public OrderResponses.Detail update(@PathVariable @Positive long orderId,
                                        @PathVariable @Positive long itemId,
                                        @Valid @RequestBody OrderItemRequests.Save request) {
        return items.update(orderId, itemId, request);
    }

    @DeleteMapping("/{itemId}")
    public OrderResponses.Detail remove(@PathVariable @Positive long orderId,
                                        @PathVariable @Positive long itemId,
                                        @RequestParam @PositiveOrZero long expectedOrderVersion) {
        return items.remove(orderId, itemId, new VersionRequest(expectedOrderVersion));
    }
}
