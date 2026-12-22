package com.orderapp.service.impl;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderItem;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.service.OrderItemService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class OrderItemServiceImpl implements OrderItemService {

    private final OrderItemRepository items;
    private final OrderAccess orderAccess;
    private final Validator validator;

    public OrderItemServiceImpl(OrderItemRepository items, OrderAccess orderAccess,
                                Validator validator) {
        this.items = items;
        this.orderAccess = orderAccess;
        this.validator = validator;
    }

    @Override
    public OrderResponses.Detail add(long orderId, OrderItemRequests.Save request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedOrderVersion());
        var product = orderAccess.activeProduct(request.productId());
        requireUniqueProduct(orderId, request.productId());
        var item = new OrderItem(order, product, request.quantity(), OrderAccess.unitPrice(request.unitPrice(), product));

        orderAccess.advanceItemChangeVersion(order, request.expectedOrderVersion());
        items.save(item);
        return readAfterChange(order, request.expectedOrderVersion());
    }

    @Override
    public OrderResponses.Detail update(long orderId, long itemId, OrderItemRequests.Save request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedOrderVersion());
        OrderItem item = requireItem(orderId, itemId);
        var product = orderAccess.activeProduct(request.productId());
        boolean changedProduct = orderAccess.referenceId(item.getProduct()) != request.productId();
        if (changedProduct) {
            requireUniqueProduct(orderId, request.productId());
        }

        orderAccess.advanceItemChangeVersion(order, request.expectedOrderVersion());
        if (changedProduct) {
            item.changeProduct(product);
        }
        item.updateDetails(request.quantity(), OrderAccess.unitPrice(request.unitPrice(), product));
        return readAfterChange(order, request.expectedOrderVersion());
    }

    @Override
    public OrderResponses.Detail remove(long orderId, long itemId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedVersion());
        OrderItem item = requireItem(orderId, itemId);

        orderAccess.advanceItemChangeVersion(order, request.expectedVersion());
        items.delete(item);
        return readAfterChange(order, request.expectedVersion());
    }

    private OrderItem requireItem(long orderId, long itemId) {
        return items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(itemId, orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order item in order " + orderId, itemId));
    }

    private void requireUniqueProduct(long orderId, long productId) {
        OrderAccess.requireUniqueProduct(items.existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(orderId, productId),
                orderId, productId);
    }

    private OrderResponses.Detail readAfterChange(Order order, long expectedVersion) {
        orderAccess.flushMutation(order, expectedVersion);
        return orderAccess.readDetail(order);
    }
}
