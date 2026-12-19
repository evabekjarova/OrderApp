package com.orderapp.service.impl;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderItem;
import com.orderapp.model.entity.Product;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.ProductRepository;
import com.orderapp.service.OrderItemService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
@Transactional
public class OrderItemServiceImpl implements OrderItemService {

    private final OrderItemRepository items;
    private final ProductRepository products;
    private final OrderAccess orderAccess;
    private final Validator validator;

    public OrderItemServiceImpl(OrderItemRepository items, ProductRepository products, OrderAccess orderAccess,
                                Validator validator) {
        this.items = items;
        this.products = products;
        this.orderAccess = orderAccess;
        this.validator = validator;
    }

    @Override
    public OrderResponses.Detail add(long orderId, OrderItemRequests.Save request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedOrderVersion());
        Product product = activeProduct(request.productId());
        requireUniqueProduct(orderId, request.productId());
        var item = new OrderItem(order, product, request.quantity(), unitPrice(request, product));

        orderAccess.advanceItemChangeVersion(order, request.expectedOrderVersion());
        items.save(item);
        return readAfterChange(order, request.expectedOrderVersion());
    }

    @Override
    public OrderResponses.Detail update(long orderId, long itemId, OrderItemRequests.Save request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedOrderVersion());
        OrderItem item = requireItem(orderId, itemId);
        Product product = activeProduct(request.productId());
        boolean changedProduct = orderAccess.referenceId(item.getProduct()) != request.productId();
        if (changedProduct) {
            requireUniqueProduct(orderId, request.productId());
        }

        orderAccess.advanceItemChangeVersion(order, request.expectedOrderVersion());
        if (changedProduct) {
            item.changeProduct(product);
        }
        item.updateDetails(request.quantity(), unitPrice(request, product));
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

    private Product activeProduct(long productId) {
        return OrderAccess.requireActiveProduct(products.findById(productId).orElse(null), productId);
    }

    private OrderItem requireItem(long orderId, long itemId) {
        return items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(itemId, orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order item in order " + orderId, itemId));
    }

    private void requireUniqueProduct(long orderId, long productId) {
        if (items.existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(orderId, productId)) {
            throw new BusinessRuleViolationException("Product with ID " + productId + " is already in order " + orderId + ".");
        }
    }

    private static BigDecimal unitPrice(OrderItemRequests.Save request, Product product) {
        return request.unitPrice() == null ? product.getUnitPrice() : request.unitPrice();
    }

    private OrderResponses.Detail readAfterChange(Order order, long expectedVersion) {
        orderAccess.flushMutation(order, expectedVersion);
        return orderAccess.readDetail(order);
    }
}
