package com.orderapp.service.impl;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.mapper.OrderMapper;
import com.orderapp.mapper.PageMapper;
import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderItem;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.OrderStatusHistoryRepository;
import com.orderapp.service.OrderService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;

@Service
@Transactional(readOnly = true)
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final OrderStatusHistoryRepository history;
    private final CustomerRepository customers;
    private final OrderAccess orderAccess;
    private final Validator validator;

    public OrderServiceImpl(OrderRepository orders, OrderItemRepository items, OrderStatusHistoryRepository history,
                            CustomerRepository customers, OrderAccess orderAccess, Validator validator) {
        this.orders = orders;
        this.items = items;
        this.history = history;
        this.customers = customers;
        this.orderAccess = orderAccess;
        this.validator = validator;
    }

    @Override
    @Transactional
    public OrderResponses.Detail create(OrderRequests.Create request) {
        ServiceChecks.validate(validator, request);
        var draft = new Order(activeCustomer(request.customerId()), request.orderDate(), request.note());
        Order saved = saveDraft(draft);
        if (!request.items().isEmpty()) {
            var productIds = new HashSet<Long>();
            var initialItems = new ArrayList<OrderItem>(request.items().size());
            for (var line : request.items()) {
                long productId = line.productId();
                OrderAccess.requireUniqueProduct(!productIds.add(productId), saved.getId(), productId);
                var product = orderAccess.activeProduct(productId);
                initialItems.add(new OrderItem(saved, product, line.quantity(), OrderAccess.unitPrice(line.unitPrice(), product)));
            }
            items.saveAll(initialItems);
        }
        orders.flush();
        return orderAccess.readDetail(saved);
    }

    @Override
    public PageResponse<OrderResponses.Summary> search(OrderRequests.Search request) {
        ServiceChecks.validate(validator, request);
        var pageable = PageMapper.toPageable(request.page(), request.sortBy().property(), request.direction());
        var page = orders.searchSummaries(request.search(), request.status(), request.customerId(), request.fromDate(),
                request.toDate(), pageable);
        return PageMapper.toResponse(page, OrderMapper::toSummary);
    }

    @Override
    @Transactional
    public OrderResponses.Detail getById(long orderId) {
        // Use the same parent lock as writers while reading the header and item projections.
        return orderAccess.readDetail(orderAccess.lockOrder(orderId));
    }

    @Override
    @Transactional
    public OrderResponses.Detail update(long orderId, OrderRequests.Update request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedVersion());
        if (orderAccess.referenceId(order.getCustomer()) != request.customerId()) {
            order.changeCustomer(activeCustomer(request.customerId()));
        }
        order.updateDetails(request.orderDate(), request.note());
        orderAccess.flushMutation(order, request.expectedVersion());
        return orderAccess.readDetail(order);
    }

    @Override
    @Transactional
    public void delete(long orderId, VersionRequest request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockDraft(orderId, request.expectedVersion());
        order.softDelete(LocalDateTime.now(ZoneOffset.UTC));
        orderAccess.flushMutation(order, request.expectedVersion());
    }

    @Override
    @Transactional
    public OrderResponses.Detail copy(long sourceOrderId, OrderRequests.Copy request) {
        ServiceChecks.validate(validator, request);
        Order source = orderAccess.lockOrder(sourceOrderId);
        Customer customer = activeCustomer(orderAccess.referenceId(source.getCustomer()));
        var sourceItems = items.findCopySourceItems(sourceOrderId);
        var draft = new Order(customer, request.orderDate(), source.getNote());

        var copyItems = new ArrayList<OrderItem>(sourceItems.size());
        for (OrderItem item : sourceItems) {
            var product = item.getProduct();
            OrderAccess.requireActiveProduct(product, product.getId());
            // Keep the price agreed on the source order and capture the current catalog name.
            copyItems.add(new OrderItem(draft, product, item.getQuantity(), item.getUnitPrice()));
        }

        // Persist the same draft referenced by the new items before inserting them.
        Order saved = saveDraft(draft);
        if (!copyItems.isEmpty()) {
            items.saveAll(copyItems);
        }
        orders.flush();
        return orderAccess.readDetail(saved);
    }

    private Order saveDraft(Order draft) {
        Order saved = orders.save(draft);
        history.save(OrderStatusHistory.initialDraft(saved));
        return saved;
    }

    private Customer activeCustomer(long customerId) {
        return OrderAccess.requireActiveCustomer(customers.findById(customerId).orElse(null), customerId);
    }
}
