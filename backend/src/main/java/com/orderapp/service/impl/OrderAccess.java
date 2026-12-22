package com.orderapp.service.impl;

import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
import com.orderapp.mapper.OrderMapper;
import com.orderapp.model.entity.BaseEntity;
import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.Product;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.ProductRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
class OrderAccess {

    private static final String RESOURCE = "Order";

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final ProductRepository products;
    private final EntityManager entityManager;

    OrderAccess(OrderRepository orders, OrderItemRepository items, ProductRepository products, EntityManager entityManager) {
        this.orders = orders;
        this.items = items;
        this.products = products;
        this.entityManager = entityManager;
    }

    Order lockOrder(long orderId) {
        return orders.findLockedByIdAndDeletedAtIsNull(orderId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE, orderId));
    }

    Order lockDraft(long orderId, long expectedVersion) {
        Order order = lockOrder(orderId);
        order.requireDraft();
        ServiceChecks.requireVersion(RESOURCE, orderId, expectedVersion, order.getVersion());
        return order;
    }

    void advanceItemChangeVersion(Order order, long expectedVersion) {
        // Hibernate advances the version immediately, even when the order itself has no dirty fields.
        try {
            entityManager.lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        } catch (OptimisticLockException exception) {
            throw new VersionConflictException(RESOURCE, order.getId(), expectedVersion, exception);
        }
    }

    void flushMutation(Order order, long expectedVersion) {
        ServiceChecks.flushVersioned(orders::flush, RESOURCE, order.getId(), expectedVersion);
    }

    OrderResponses.Detail readDetail(Order order) {
        long id = order.getId();
        var header = orders.findHeaderById(id).orElseThrow(() -> new ResourceNotFoundException(RESOURCE, id));
        return OrderMapper.toDetail(header, items.findDetailsByOrderId(id), order.getCreatedAt(), order.getUpdatedAt());
    }

    long referenceId(BaseEntity reference) {
        return (Long) entityManager.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(reference);
    }

    static Customer requireActiveCustomer(Customer customer, long customerId) {
        if (customer == null) {
            throw new ResourceNotFoundException("Customer", customerId);
        }
        if (customer.getArchivedAt() != null) {
            throw new BusinessRuleViolationException("Customer with ID " + customerId + " is archived.");
        }
        return customer;
    }

    static Product requireActiveProduct(Product product, long productId) {
        if (product == null) {
            throw new ResourceNotFoundException("Product", productId);
        }
        if (product.getArchivedAt() != null) {
            throw new BusinessRuleViolationException("Product with ID " + productId + " is archived.");
        }
        return product;
    }

    Product activeProduct(long productId) {
        return requireActiveProduct(products.findById(productId).orElse(null), productId);
    }

    static BigDecimal unitPrice(BigDecimal agreedPrice, Product product) {
        return agreedPrice == null ? product.getUnitPrice() : agreedPrice;
    }

    static void requireUniqueProduct(boolean duplicate, long orderId, long productId) {
        if (duplicate) {
            throw new BusinessRuleViolationException("Product with ID " + productId + " is already in order " + orderId + ".");
        }
    }
}
