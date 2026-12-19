package com.orderapp.service.impl;

import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.InsufficientStockException;
import com.orderapp.exception.InvalidInventoryOperationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
import com.orderapp.model.entity.BaseEntity;
import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.EmailNotification;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.EmailDeliveryStatus;
import com.orderapp.model.enums.EmailNotificationType;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.repository.EmailNotificationRepository;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.OrderStatusHistoryRepository;
import com.orderapp.repository.ProductRepository;
import com.orderapp.repository.StockMovementRepository;
import com.orderapp.repository.projection.OrderHeader;
import com.orderapp.repository.projection.OrderItemDetail;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static com.orderapp.model.enums.OrderStatus.CANCELLED;
import static com.orderapp.model.enums.OrderStatus.CONFIRMED;
import static com.orderapp.model.enums.OrderStatus.DRAFT;
import static com.orderapp.model.enums.OrderStatus.PROCESSING;
import static com.orderapp.model.enums.OrderStatus.SHIPPED;
import static com.orderapp.model.enums.StockMovementType.ORDER_DEDUCTION;
import static com.orderapp.model.enums.StockMovementType.ORDER_RESTORE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderStatusServiceTest {

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final long ORDER = 40;
    private static final long CUSTOMER = 5;
    private static final long FIRST = 11;
    private static final long SECOND = 19;
    private static final LocalDateTime TIME = LocalDateTime.of(2026, 12, 19, 12, 0);

    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final StockMovementRepository movements = mock(StockMovementRepository.class);
    private final OrderStatusHistoryRepository history = mock(OrderStatusHistoryRepository.class);
    private final EmailNotificationRepository notifications = mock(EmailNotificationRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final OrderAccess access = new OrderAccess(orders, items, entityManager);
    private final OrderStatusServiceImpl service = new OrderStatusServiceImpl(
            access, orders, items, customers, products, movements, history, notifications, VALIDATORS.getValidator());

    @BeforeEach
    void configureMocks() {
        var factory = mock(EntityManagerFactory.class);
        var identifiers = mock(PersistenceUnitUtil.class);
        when(entityManager.getEntityManagerFactory()).thenReturn(factory);
        when(factory.getPersistenceUnitUtil()).thenReturn(identifiers);
        when(identifiers.getIdentifier(any()))
                .thenAnswer(invocation -> ((BaseEntity) invocation.getArgument(0)).getId());
        when(history.save(any(OrderStatusHistory.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATORS.close();
    }

    @Test
    void confirmsPreservingSnapshotsAndPricesWithOrderedLocksAndPdfOutbox() {
        Order order = order("snapshot@example.com", DRAFT);
        order.getCustomer().updateDetails("New customer name", "current@example.com", null, null);
        Product first = product(FIRST, 8);
        Product second = product(SECOND, 9);
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        var firstLine = line(FIRST, 3, "1.75");
        var secondLine = line(SECOND, 4, "2.20");
        givenItems(secondLine, firstLine);

        var response = service.changeStatus(ORDER, change(CONFIRMED, " Accepted "));

        assertThat(response.status()).isEqualTo(CONFIRMED);
        assertThat(response.confirmedAt()).isNotNull();
        assertThat(response.version()).isEqualTo(1);
        assertThat(response.customerName()).isEqualTo("Original customer");
        assertThat(response.items().getLast().unitPrice()).isEqualTo(new BigDecimal("1.75"));
        assertThat(response.totalAmount()).isEqualTo(new BigDecimal("14.05"));
        assertThat(first.getStockQuantity()).isEqualTo(5);
        assertThat(second.getStockQuantity()).isEqualTo(5);

        var saved = movementCaptor();
        var event = ArgumentCaptor.forClass(OrderStatusHistory.class);
        var email = ArgumentCaptor.forClass(EmailNotification.class);
        var calls = inOrder(orders, customers, products, movements, history, notifications);
        calls.verify(orders).findLockedByIdAndDeletedAtIsNull(ORDER);
        calls.verify(customers).findLockedById(CUSTOMER);
        calls.verify(products).findLockedById(FIRST);
        calls.verify(products).findLockedById(SECOND);
        calls.verify(movements).saveAll(saved.capture());
        calls.verify(history).save(event.capture());
        calls.verify(notifications).save(email.capture());
        calls.verify(orders).flush();
        calls.verify(orders).findHeaderById(ORDER);
        assertThat(saved.getValue()).satisfiesExactly(
                entry -> assertMovement(entry, order, first, ORDER_DEDUCTION, 8, 5),
                entry -> assertMovement(entry, order, second, ORDER_DEDUCTION, 9, 5));
        assertThat(event.getValue().getFromStatus()).isEqualTo(DRAFT);
        assertThat(event.getValue().getToStatus()).isEqualTo(CONFIRMED);
        assertThat(event.getValue().getReason()).isEqualTo("Accepted");
        assertThat(email.getValue().getStatusHistory()).isSameAs(event.getValue());
        assertThat(email.getValue().getRecipientEmail()).isEqualTo("snapshot@example.com");
        assertThat(email.getValue().getNotificationType()).isEqualTo(EmailNotificationType.ORDER_CONFIRMATION);
        assertThat(email.getValue().getDeliveryStatus()).isEqualTo(EmailDeliveryStatus.PENDING);
        assertThat(email.getValue().getNextAttemptAt()).isEqualTo(response.confirmedAt());
        assertThat(email.getValue().isPdfAttachmentRequired()).isTrue();
        verify(products, never()).deductAvailableStock(anyLong(), anyLong());
    }

    @Test
    void rejectsAnEmptyOrderBeforeTouchingStock() {
        order(null, DRAFT);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("no items");
        verifyNoInteractions(customers, products, movements, history, notifications);
    }

    @Test
    void reportsInsufficientStockWithProductAndQuantitiesBeforeChangingEitherProduct() {
        Order order = order(null, DRAFT);
        Product first = product(FIRST, 8);
        Product second = product(SECOND, 2);
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        givenItems(line(FIRST, 3, "1.75"), line(SECOND, 4, "2.20"));

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null)))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("product 19").hasMessageContaining("required 4").hasMessageContaining("available 2");
        assertThat(first.getStockQuantity()).isEqualTo(8);
        assertThat(second.getStockQuantity()).isEqualTo(2);
        assertThat(order.getStatus()).isEqualTo(DRAFT);
        verify(movements, never()).saveAll(any());
        verifyNoInteractions(history, notifications);
    }

    @ParameterizedTest
    @CsvSource({"DRAFT,SHIPPED", "CONFIRMED,DRAFT", "PROCESSING,PROCESSING", "SHIPPED,CANCELLED",
            "DELIVERED,CANCELLED", "CANCELLED,CONFIRMED"})
    void rejectsInvalidTransitions(OrderStatus from, OrderStatus target) {
        Order order = order(null, from);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(target, "Reason provided")))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("cannot change");
        assertThat(order.getStatus()).isEqualTo(from);
        verifyNoInteractions(products, movements, history, notifications);
    }

    @Test
    void rejectsStaleAndUnavailableOrdersBeforeStartingTheWorkflow() {
        order(null, DRAFT);

        assertThatThrownBy(() -> service.changeStatus(ORDER, new OrderRequests.ChangeStatus(CONFIRMED, 5L, null)))
                .isInstanceOf(VersionConflictException.class);
        assertThatThrownBy(() -> service.changeStatus(99L, change(CONFIRMED, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(products, movements, history, notifications);
    }

    @Test
    void requiresCancellationReasonAndCancelsDraftWithoutStockOrOutbox() {
        Order order = order("snapshot@example.com", DRAFT);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "  ")))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("reason");
        var result = service.changeStatus(ORDER, change(CANCELLED, " Duplicate request "));

        assertThat(result.status()).isEqualTo(CANCELLED);
        assertThat(result.confirmedAt()).isNull();
        assertThat(order.getStatus()).isEqualTo(CANCELLED);
        var event = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(history).save(event.capture());
        assertThat(event.getValue().getFromStatus()).isEqualTo(DRAFT);
        assertThat(event.getValue().getReason()).isEqualTo("Duplicate request");
        verifyNoInteractions(products, movements, notifications);
    }

    @ParameterizedTest
    @EnumSource(value = OrderStatus.class, names = {"CONFIRMED", "PROCESSING"})
    void restoresOriginalDeductionsIncludingAnArchivedProduct(OrderStatus previous) {
        Order order = order("snapshot@example.com", previous);
        Product first = product(FIRST, 1);
        Product second = product(SECOND, 2);
        first.archive(TIME);
        givenItems(line(SECOND, 3, "2.20"), line(FIRST, 4, "1.75"));
        when(movements.findOrderDeductions(ORDER)).thenReturn(List.of(
                StockMovement.orderDeduction(order, second, 5), StockMovement.orderDeduction(order, first, 5)));

        var result = service.changeStatus(ORDER, change(CANCELLED, "Order no longer needed"));

        assertThat(first.getStockQuantity()).isEqualTo(5);
        assertThat(first.getArchivedAt()).isEqualTo(TIME);
        assertThat(second.getStockQuantity()).isEqualTo(5);
        assertThat(result.confirmedAt()).isEqualTo(TIME);
        assertThat(result.status()).isEqualTo(CANCELLED);

        var captured = movementCaptor();
        var calls = inOrder(orders, products, movements);
        calls.verify(orders).findLockedByIdAndDeletedAtIsNull(ORDER);
        calls.verify(products).findLockedById(FIRST);
        calls.verify(products).findLockedById(SECOND);
        calls.verify(movements).saveAll(captured.capture());
        assertThat(captured.getValue()).satisfiesExactly(
                entry -> assertMovement(entry, order, first, ORDER_RESTORE, 1, 5),
                entry -> assertMovement(entry, order, second, ORDER_RESTORE, 2, 5));
        assertThat(captured.getValue()).allSatisfy(entry -> assertThat(entry.getReason()).isEqualTo("Order no longer needed"));
        var outbox = ArgumentCaptor.forClass(EmailNotification.class);
        verify(notifications).save(outbox.capture());
        assertThat(outbox.getValue().getStatusHistory().getFromStatus()).isEqualTo(previous);
        assertThat(outbox.getValue().getNotificationType()).isEqualTo(EmailNotificationType.ORDER_STATUS_CHANGED);
        assertThat(outbox.getValue().isPdfAttachmentRequired()).isFalse();
        verifyNoInteractions(customers);
    }

    @ParameterizedTest
    @CsvSource({"CONFIRMED,PROCESSING", "PROCESSING,SHIPPED", "SHIPPED,DELIVERED"})
    void recordsSubsequentStatusEventsWithoutStockChanges(OrderStatus previous, OrderStatus next) {
        order("snapshot@example.com", previous);

        var result = service.changeStatus(ORDER, change(next, null));

        assertThat(result.status()).isEqualTo(next);
        assertThat(result.confirmedAt()).isEqualTo(TIME);
        var outbox = ArgumentCaptor.forClass(EmailNotification.class);
        verify(notifications).save(outbox.capture());
        assertThat(outbox.getValue().getStatusHistory().getFromStatus()).isEqualTo(previous);
        assertThat(outbox.getValue().getStatusHistory().getToStatus()).isEqualTo(next);
        assertThat(outbox.getValue().getNotificationType()).isEqualTo(EmailNotificationType.ORDER_STATUS_CHANGED);
        assertThat(outbox.getValue().isPdfAttachmentRequired()).isFalse();
        verifyNoInteractions(customers, products, movements);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "invalid-address"})
    void confirmsWithoutAUsableEmailAddress(String recipient) {
        Order order = order(recipient, DRAFT);
        Product product = product(FIRST, 5);
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        givenItems(line(FIRST, 2, "2.00"));

        assertThat(service.changeStatus(ORDER, change(CONFIRMED, null)).status()).isEqualTo(CONFIRMED);
        assertThat(product.getStockQuantity()).isEqualTo(3);
        verify(history).save(any());
        verifyNoInteractions(notifications);
    }

    @Test
    void rejectsArchivedCustomerOrProductOnConfirmation() {
        Order order = order(null, DRAFT);
        Product first = product(FIRST, 8);
        givenItems(line(FIRST, 3, "1.75"));
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        order.getCustomer().archive(TIME);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("Customer with ID 5 is archived");
        order.getCustomer().reactivate();
        first.archive(TIME);
        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("Product with ID 11 is archived");
        verify(movements, never()).saveAll(any());
        verifyNoInteractions(history, notifications);
    }

    @Test
    void rejectsDuplicateDeductionAndRestorationBeforeLockingProducts() {
        Order order = order(null, DRAFT);
        givenItems(line(FIRST, 3, "1.75"));
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        when(movements.existsByOrder_IdAndMovementType(ORDER, ORDER_DEDUCTION)).thenReturn(true);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null)))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("already been deducted");

        order.transitionTo(CONFIRMED, TIME);
        when(movements.existsByOrder_IdAndMovementType(ORDER, ORDER_RESTORE)).thenReturn(true);
        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "Cancelled")))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("already been restored");
        verify(movements, never()).saveAll(any());
        verifyNoInteractions(products, history, notifications);
    }

    @Test
    void rejectsMissingPartialAndMismatchedDeductionHistory() {
        Order order = order(null, CONFIRMED);
        Product first = product(FIRST, 3);
        givenItems(line(FIRST, 4, "2.00"), line(SECOND, 2, "2.00"));

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "Cancelled")))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("missing");

        when(movements.findOrderDeductions(ORDER)).thenReturn(List.of(StockMovement.orderDeduction(order, first, 7)));
        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "Cancelled")))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("incomplete");

        when(movements.findOrderDeductions(ORDER)).thenReturn(List.of(StockMovement.orderDeduction(order, first, 8)));
        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "Cancelled")))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("Inconsistent");
        verify(products, never()).findLockedById(anyLong());
        verify(movements, never()).saveAll(any());
    }

    @Test
    void rejectsRestorationOverflowBeforeWritingMovementOrStatus() {
        Order order = order(null, CONFIRMED);
        Product original = product(FIRST, 0);
        StockMovement deduction = StockMovement.orderDeduction(order, original, 1);
        Product current = product(FIRST, Long.MAX_VALUE);
        when(movements.findOrderDeductions(ORDER)).thenReturn(List.of(deduction));
        givenItems(line(FIRST, 1, "2.00"));

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CANCELLED, "Cancelled")))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("supported quantity");
        assertThat(current.getStockQuantity()).isEqualTo(Long.MAX_VALUE);
        assertThat(order.getStatus()).isEqualTo(CONFIRMED);
        verify(movements, never()).saveAll(any());
        verifyNoInteractions(history, notifications);
    }

    @Test
    void propagatesOutboxWriteFailureWithoutReturningADetailResponse() {
        Order order = order("snapshot@example.com", DRAFT);
        product(FIRST, 5);
        when(customers.findLockedById(CUSTOMER)).thenReturn(Optional.of(order.getCustomer()));
        givenItems(line(FIRST, 2, "2.00"));
        var failure = new DataIntegrityViolationException("Outbox insert rejected");
        when(notifications.save(any(EmailNotification.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.changeStatus(ORDER, change(CONFIRMED, null))).isSameAs(failure);
        verify(movements).saveAll(any());
        verify(history).save(any());
        verify(orders, never()).flush();
        verify(orders, never()).findHeaderById(ORDER);
    }

    @Test
    void mapsHistoryInRepositoryOrderIncludingTheInitialEntry() {
        Order order = order(null, DRAFT);
        OrderStatusHistory initial = OrderStatusHistory.initialDraft(order);
        order.transitionTo(CONFIRMED, TIME);
        OrderStatusHistory confirmed = OrderStatusHistory.transition(order, DRAFT, null);
        ReflectionTestUtils.setField(initial, "id", 77L);
        ReflectionTestUtils.setField(confirmed, "id", 78L);
        when(orders.findById(ORDER)).thenReturn(Optional.of(order));
        when(history.findAllByOrder_IdOrderByChangedAtAscIdAsc(ORDER)).thenReturn(List.of(initial, confirmed));

        assertThat(service.getHistory(ORDER)).satisfiesExactly(
                entry -> {
                    assertThat(entry.id()).isEqualTo(77);
                    assertThat(entry.fromStatus()).isNull();
                    assertThat(entry.toStatus()).isEqualTo(DRAFT);
                },
                entry -> {
                    assertThat(entry.id()).isEqualTo(78);
                    assertThat(entry.fromStatus()).isEqualTo(DRAFT);
                    assertThat(entry.toStatus()).isEqualTo(CONFIRMED);
                });
        assertThatThrownBy(() -> service.getHistory(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private Order order(String email, OrderStatus status) {
        var customer = new Customer("Original customer", email, null, "Address");
        ReflectionTestUtils.setField(customer, "id", CUSTOMER);
        Order order = new Order(customer, TIME.toLocalDate(), null);
        ReflectionTestUtils.setField(order, "id", ORDER);
        ReflectionTestUtils.setField(order, "orderNumber", "ORD-000040");
        ReflectionTestUtils.setField(order, "createdAt", TIME);
        if (status == CANCELLED) {
            order.transitionTo(CANCELLED, TIME);
        } else {
            for (OrderStatus step : List.of(DRAFT, CONFIRMED, PROCESSING, SHIPPED, OrderStatus.DELIVERED)) {
                if (step != DRAFT) {
                    order.transitionTo(step, TIME);
                }
                if (step == status) {
                    break;
                }
            }
        }

        when(orders.findLockedByIdAndDeletedAtIsNull(ORDER)).thenReturn(Optional.of(order));
        var header = mock(OrderHeader.class);
        when(header.getId()).thenReturn(ORDER);
        when(header.getCustomerName()).thenReturn(order.getCustomerName());
        when(header.getStatus()).thenAnswer(invocation -> order.getStatus());
        when(header.getConfirmedAt()).thenAnswer(invocation -> order.getConfirmedAt());
        when(header.getVersion()).thenAnswer(invocation -> order.getVersion());
        when(header.getTotalAmount()).thenReturn(new BigDecimal("14.05"));
        when(orders.findHeaderById(ORDER)).thenReturn(Optional.of(header));
        doAnswer(invocation -> {
            ReflectionTestUtils.setField(order, "version", 1L);
            return null;
        }).when(orders).flush();
        return order;
    }

    private Product product(long id, long balance) {
        var product = new Product("Product " + id, new BigDecimal("10.00"), balance, 0);
        ReflectionTestUtils.setField(product, "id", id);
        when(products.findLockedById(id)).thenReturn(Optional.of(product));
        return product;
    }

    private void givenItems(OrderItemDetail... orderItems) {
        when(items.findDetailsByOrderId(ORDER)).thenReturn(List.of(orderItems));
    }

    private static OrderItemDetail line(long productId, int quantity, String price) {
        var item = mock(OrderItemDetail.class);
        when(item.getProductId()).thenReturn(productId);
        when(item.getQuantity()).thenReturn(quantity);
        when(item.getUnitPrice()).thenReturn(new BigDecimal(price));
        return item;
    }

    private static OrderRequests.ChangeStatus change(OrderStatus status, String reason) {
        return new OrderRequests.ChangeStatus(status, 0L, reason);
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Iterable<StockMovement>> movementCaptor() {
        return ArgumentCaptor.forClass(Iterable.class);
    }

    private static void assertMovement(StockMovement movement, Order order, Product product, StockMovementType type,
                                       long before, long after) {
        assertThat(movement.getOrder()).isSameAs(order);
        assertThat(movement.getProduct()).isSameAs(product);
        assertThat(movement.getMovementType()).isEqualTo(type);
        assertThat(movement.getBalanceBefore()).isEqualTo(before);
        assertThat(movement.getBalanceAfter()).isEqualTo(after);
        assertThat(movement.getQuantityDelta()).isEqualTo(after - before);
    }
}
