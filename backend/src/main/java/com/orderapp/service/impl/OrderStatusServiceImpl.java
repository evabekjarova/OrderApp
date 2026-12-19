package com.orderapp.service.impl;

import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.InvalidInventoryOperationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.mapper.HistoryMapper;
import com.orderapp.model.entity.EmailNotification;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.repository.EmailNotificationRepository;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.OrderStatusHistoryRepository;
import com.orderapp.repository.ProductRepository;
import com.orderapp.repository.StockMovementRepository;
import com.orderapp.service.OrderStatusService;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

import static com.orderapp.validation.InputText.trimToNull;

@Service
@Transactional(readOnly = true)
public class OrderStatusServiceImpl implements OrderStatusService {

    private final OrderAccess orderAccess;
    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CustomerRepository customers;
    private final ProductRepository products;
    private final StockMovementRepository movements;
    private final OrderStatusHistoryRepository history;
    private final EmailNotificationRepository notifications;
    private final Validator validator;

    public OrderStatusServiceImpl(OrderAccess orderAccess, OrderRepository orders, OrderItemRepository items,
                                  CustomerRepository customers, ProductRepository products,
                                  StockMovementRepository movements, OrderStatusHistoryRepository history,
                                  EmailNotificationRepository notifications, Validator validator) {
        this.orderAccess = orderAccess;
        this.orders = orders;
        this.items = items;
        this.customers = customers;
        this.products = products;
        this.movements = movements;
        this.history = history;
        this.notifications = notifications;
        this.validator = validator;
    }

    @Override
    @Transactional
    public OrderResponses.Detail changeStatus(long orderId, OrderRequests.ChangeStatus request) {
        ServiceChecks.validate(validator, request);
        Order order = orderAccess.lockOrder(orderId);
        ServiceChecks.requireVersion("Order", orderId, request.expectedVersion(), order.getVersion());
        OrderStatus previous = order.getStatus();
        OrderStatus target = request.targetStatus();
        order.requireTransitionTo(target);

        String reason = request.reason();
        boolean draftCancellation = target == OrderStatus.CANCELLED && previous == OrderStatus.DRAFT;
        if (target == OrderStatus.CANCELLED && reason == null) {
            throw new BusinessRuleViolationException("A cancellation reason is required.");
        }

        List<StockMovement> stockChanges = switch (target) {
            case CONFIRMED -> deductStock(order);
            case CANCELLED -> draftCancellation ? List.of() : restoreStock(order, reason);
            default -> List.of();
        };
        if (!stockChanges.isEmpty()) {
            movements.saveAll(stockChanges);
        }

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        order.transitionTo(target, now);
        OrderStatusHistory event = history.save(OrderStatusHistory.transition(order, previous, reason));
        if (!draftCancellation) {
            enqueueNotification(order, event, now);
        }

        orderAccess.flushMutation(order, request.expectedVersion());
        return orderAccess.readDetail(order);
    }

    @Override
    public List<OrderResponses.StatusHistoryEntry> getHistory(long orderId) {
        orders.findById(orderId).orElseThrow(() -> new ResourceNotFoundException("Order", orderId));
        return history.findAllByOrder_IdOrderByChangedAtAscIdAsc(orderId).stream()
                .map(HistoryMapper::toStatusHistoryEntry).toList();
    }

    private List<StockMovement> deductStock(Order order) {
        long orderId = order.getId();
        var quantities = orderQuantities(orderId);
        if (quantities.isEmpty()) {
            throw new BusinessRuleViolationException("Order " + orderId + " has no items to confirm.");
        }
        long customerId = orderAccess.referenceId(order.getCustomer());
        OrderAccess.requireActiveCustomer(customers.findLockedById(customerId).orElse(null), customerId);
        rejectExistingMovement(orderId, StockMovementType.ORDER_DEDUCTION, "Stock has already been deducted");

        var lockedStock = lockProducts(quantities);
        for (LockedStock stock : lockedStock) {
            var product = stock.product();
            OrderAccess.requireActiveProduct(product, product.getId());
            product.requireAvailableStock(stock.quantity());
        }

        var deductions = new ArrayList<StockMovement>(lockedStock.size());
        for (LockedStock stock : lockedStock) {
            long before = stock.product().deductForOrder(stock.quantity());
            deductions.add(StockMovement.orderDeduction(order, stock.product(), before));
        }
        return deductions;
    }

    private List<StockMovement> restoreStock(Order order, String reason) {
        long orderId = order.getId();
        rejectExistingMovement(orderId, StockMovementType.ORDER_RESTORE, "Stock has already been restored");
        var deductions = movements.findOrderDeductions(orderId);
        if (deductions.isEmpty()) {
            throw new InvalidInventoryOperationException("Original stock deductions are missing for order " + orderId + ".");
        }

        // The order lines verify completeness; the original movements supply the quantities to restore.
        var remaining = orderQuantities(orderId);
        var quantities = new TreeMap<Long, Long>();
        for (StockMovement deduction : deductions) {
            long productId = orderAccess.referenceId(deduction.getProduct());
            Long expected = remaining.remove(productId);
            if (expected == null || deduction.getQuantityDelta() != -expected) {
                throw new InvalidInventoryOperationException("Inconsistent original deduction for product " + productId
                        + " in order " + orderId + ".");
            }
            quantities.put(productId, -deduction.getQuantityDelta());
        }
        if (!remaining.isEmpty()) {
            throw new InvalidInventoryOperationException("Original stock deductions are incomplete for order " + orderId + ".");
        }

        var lockedStock = lockProducts(quantities);
        var restorations = new ArrayList<StockMovement>(lockedStock.size());
        for (LockedStock stock : lockedStock) {
            long before = stock.product().restoreForOrder(stock.quantity());
            restorations.add(StockMovement.orderRestoration(order, stock.product(), before, reason));
        }
        return restorations;
    }

    private SortedMap<Long, Long> orderQuantities(long orderId) {
        // Each order can contain a product only once, as enforced by the database.
        var quantities = new TreeMap<Long, Long>();
        for (var item : items.findDetailsByOrderId(orderId)) {
            quantities.put(item.getProductId(), (long) item.getQuantity());
        }
        return quantities;
    }

    private List<LockedStock> lockProducts(SortedMap<Long, Long> quantities) {
        var locked = new ArrayList<LockedStock>(quantities.size());
        for (var entry : quantities.entrySet()) {
            long productId = entry.getKey();
            Product product = products.findLockedById(productId)
                    .orElseThrow(() -> new ResourceNotFoundException("Product", productId));
            locked.add(new LockedStock(product, entry.getValue()));
        }
        return locked;
    }

    private void rejectExistingMovement(long orderId, StockMovementType type, String message) {
        if (movements.existsByOrder_IdAndMovementType(orderId, type)) {
            throw new InvalidInventoryOperationException(message + " for order " + orderId + ".");
        }
    }

    private void enqueueNotification(Order order, OrderStatusHistory event, LocalDateTime now) {
        String recipient = trimToNull(order.getCustomerEmail());
        if (recipient == null || !validator.validateValue(EmailNotification.class, "recipientEmail", recipient).isEmpty()) {
            return;
        }

        String statusText = switch (event.getToStatus()) {
            case CONFIRMED -> "confirmed";
            case PROCESSING -> "being processed";
            case SHIPPED -> "shipped";
            case DELIVERED -> "delivered";
            case CANCELLED -> "cancelled";
            case DRAFT -> throw new IllegalArgumentException("A draft cannot produce a status notification.");
        };
        String orderName = "Order " + order.getOrderNumber();
        String subject = orderName + " " + statusText;
        String body = orderName + " is " + statusText + ".";
        notifications.save(EmailNotification.pending(event, recipient, subject, body, now));
    }

    private record LockedStock(Product product, long quantity) {
    }
}
