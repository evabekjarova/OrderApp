package com.orderapp.service.impl;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
import com.orderapp.model.entity.BaseEntity;
import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderItem;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.entity.Product;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.repository.CustomerRepository;
import com.orderapp.repository.OrderItemRepository;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.OrderStatusHistoryRepository;
import com.orderapp.repository.ProductRepository;
import com.orderapp.repository.projection.OrderHeader;
import com.orderapp.repository.projection.OrderItemDetail;
import com.orderapp.repository.projection.OrderSummary;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class OrderServicesTest {

    private static final ValidatorFactory VALIDATORS = Validation.buildDefaultValidatorFactory();
    private static final LocalDate DATE = LocalDate.of(2026, 12, 19);
    private static final LocalDateTime TIME = DATE.atStartOfDay();
    private static final long ORDER_ID = 41L;
    private static final long CUSTOMER_ID = 7L;
    private static final long FIRST_PRODUCT_ID = 12L;
    private static final long SECOND_PRODUCT_ID = 13L;
    private static final long ITEM_ID = 50L;

    private final OrderRepository orders = mock(OrderRepository.class);
    private final OrderItemRepository items = mock(OrderItemRepository.class);
    private final OrderStatusHistoryRepository history = mock(OrderStatusHistoryRepository.class);
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final ProductRepository products = mock(ProductRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final OrderAccess access = new OrderAccess(orders, items, entityManager);
    private final OrderServiceImpl orderService = new OrderServiceImpl(
            orders, items, history, customers, access, VALIDATORS.getValidator());
    private final OrderItemServiceImpl itemService = new OrderItemServiceImpl(
            items, products, access, VALIDATORS.getValidator());

    @BeforeEach
    void setUpIdentifierLookup() {
        var factory = mock(EntityManagerFactory.class);
        var identifiers = mock(PersistenceUnitUtil.class);
        when(entityManager.getEntityManagerFactory()).thenReturn(factory);
        when(factory.getPersistenceUnitUtil()).thenReturn(identifiers);
        when(identifiers.getIdentifier(any())).thenAnswer(invocation -> ((BaseEntity) invocation.getArgument(0)).getId());
    }

    @AfterAll
    static void closeValidatorFactory() {
        VALIDATORS.close();
    }

    @Test
    void createsDraftWithGeneratedNumberSnapshotAndOnlyInitialHistory() {
        Customer customer = customer(CUSTOMER_ID, "North Clinic");
        when(customers.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        stubsForNewDraft(ORDER_ID, "0.00");

        var response = orderService.create(new OrderRequests.Create(CUSTOMER_ID, DATE, " Deliver before noon "));

        assertThat(response.orderNumber()).isEqualTo("ORD-000041");
        assertThat(response.status()).isEqualTo(OrderStatus.DRAFT);
        assertThat(response.currencyCode()).isEqualTo("EUR");
        assertThat(response.customerEmail()).isEqualTo("customer@example.com");
        assertThat(response.customerBillingAddress()).isEqualTo("Billing address");
        assertThat(response.note()).isEqualTo("Deliver before noon");
        assertThat(response.items()).isEmpty();
        assertThat(response.totalAmount()).isEqualTo(new BigDecimal("0.00"));
        assertThat(response.createdAt()).isEqualTo(TIME);

        var savedOrder = ArgumentCaptor.forClass(Order.class);
        var event = ArgumentCaptor.forClass(OrderStatusHistory.class);
        var calls = inOrder(orders, history, items);
        calls.verify(orders).save(savedOrder.capture());
        calls.verify(history).save(event.capture());
        calls.verify(orders).flush();
        calls.verify(orders).findHeaderById(ORDER_ID);
        calls.verify(items).findDetailsByOrderId(ORDER_ID);
        assertInitialHistory(event.getValue(), savedOrder.getValue());
        verifyNoInteractions(products);
    }

    @Test
    void searchesTheMasterListAndPreservesTheProjectedTotalAndRowCount() {
        var summary = mock(OrderSummary.class);
        when(summary.getId()).thenReturn(ORDER_ID);
        when(summary.getItemCount()).thenReturn(2L);
        when(summary.getTotalAmount()).thenReturn(new BigDecimal("123.45"));
        var page = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "totalAmount", "id"));
        when(orders.searchSummaries("Clinic", OrderStatus.DRAFT, CUSTOMER_ID, DATE, DATE.plusDays(1), page))
                .thenReturn(new PageImpl<>(List.of(summary), page, 3));

        var request = new OrderRequests.Search("Clinic", OrderStatus.DRAFT, CUSTOMER_ID, DATE, DATE.plusDays(1),
                OrderRequests.SortField.TOTAL_AMOUNT, PageOptions.Direction.DESC, new PageOptions(1, 2));
        var result = orderService.search(request);

        assertThat(result.totalElements()).isEqualTo(3);
        assertThat(result.content()).singleElement().satisfies(row -> {
            assertThat(row.id()).isEqualTo(ORDER_ID);
            assertThat(row.itemCount()).isEqualTo(2);
            assertThat(row.totalAmount()).isEqualTo(new BigDecimal("123.45"));
        });
    }

    @Test
    void locksTheOrderWhileReadingItsDetailAndKeepsTheDatabaseAmounts() {
        Order order = existingDraft();
        stubDetail(order, "99.99", itemProjection(FIRST_PRODUCT_ID, 3, "10.00", "17.50"));

        var result = orderService.getById(ORDER_ID);

        assertThat(result.totalAmount()).isEqualTo(new BigDecimal("99.99"));
        assertThat(result.items()).singleElement().satisfies(item ->
                assertThat(item.lineTotal()).isEqualTo(new BigDecimal("17.50")));
        var calls = inOrder(orders, items);
        calls.verify(orders).findLockedByIdAndDeletedAtIsNull(ORDER_ID);
        calls.verify(orders).findHeaderById(ORDER_ID);
        calls.verify(items).findDetailsByOrderId(ORDER_ID);
        verify(orders, never()).flush();
    }

    @Test
    void updatesDraftWithoutRefreshingSnapshotOfTheSameCustomer() {
        Order order = existingDraft();
        order.getCustomer().updateDetails("Current clinic", "current@example.com", null, "New address");
        stubDetail(order, "0.00");
        doAnswer(invocation -> {
            ReflectionTestUtils.setField(order, "version", 1L);
            return null;
        }).when(orders).flush();

        var result = orderService.update(ORDER_ID, new OrderRequests.Update(CUSTOMER_ID, DATE.plusDays(1), " ", 0L));

        assertThat(result.orderDate()).isEqualTo(DATE.plusDays(1));
        assertThat(result.note()).isNull();
        assertThat(result.customerName()).isEqualTo("Original clinic");
        assertThat(result.customerEmail()).isEqualTo("customer@example.com");
        assertThat(result.version()).isEqualTo(1L);
        verifyNoInteractions(customers, history, products);
    }

    @Test
    void refreshesTheSnapshotWhenSelectingAnotherActiveCustomer() {
        Order order = existingDraft();
        Customer newCustomer = customer(8L, "Second Clinic");
        newCustomer.updateDetails("Second Clinic", "second@example.com", null, "Second address");
        when(customers.findById(8L)).thenReturn(Optional.of(newCustomer));
        stubDetail(order, "0.00");

        var result = orderService.update(ORDER_ID, new OrderRequests.Update(8L, DATE, null, 0L));

        assertThat(order.getCustomer()).isSameAs(newCustomer);
        assertThat(result.customerName()).isEqualTo("Second Clinic");
        assertThat(result.customerEmail()).isEqualTo("second@example.com");
        assertThat(result.customerBillingAddress()).isEqualTo("Second address");
        verifyNoInteractions(history);
    }

    @Test
    void softDeletesDraftWithoutRemovingItsItemsOrHistory() {
        Order order = existingDraft();

        orderService.delete(ORDER_ID, new VersionRequest(0L));

        assertThat(order.getDeletedAt()).isNotNull();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.DRAFT);
        verify(orders).flush();
        verifyNoInteractions(items, history, products, customers);
    }

    @Test
    void rejectsMutationsForNonDraftOrdersAndNormalReadsOfMissingOrders() {
        Order order = existingDraft();
        ReflectionTestUtils.setField(order, "status", OrderStatus.CONFIRMED);

        assertThatThrownBy(() -> orderService.update(ORDER_ID, new OrderRequests.Update(CUSTOMER_ID, DATE, null, 0L)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("draft");
        assertThatThrownBy(() -> orderService.delete(ORDER_ID, new VersionRequest(0L)))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> itemService.add(ORDER_ID, orderItemRequest(FIRST_PRODUCT_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class);
        assertThatThrownBy(() -> orderService.getById(99L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> itemService.remove(99L, ITEM_ID, new VersionRequest(0L)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(orders, never()).flush();
        verifyNoInteractions(items, products);
    }

    @Test
    void addsAnItemAtCatalogPriceAndAdvancesTheParentBeforeReadingTotals() {
        Order order = existingDraft();
        Product product = product(FIRST_PRODUCT_ID, "Gauze", "8.15");
        when(products.findById(FIRST_PRODUCT_ID)).thenReturn(Optional.of(product));
        fakeHibernateVersionAdvance(order);
        stubDetail(order, "24.45", itemProjection(FIRST_PRODUCT_ID, 3, "8.15", "24.45"));

        var result = itemService.add(ORDER_ID, orderItemRequest(FIRST_PRODUCT_ID, null));

        var item = ArgumentCaptor.forClass(OrderItem.class);
        var calls = inOrder(orders, items, entityManager);
        calls.verify(orders).findLockedByIdAndDeletedAtIsNull(ORDER_ID);
        calls.verify(items).existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(ORDER_ID, FIRST_PRODUCT_ID);
        calls.verify(entityManager).lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        calls.verify(items).save(item.capture());
        calls.verify(orders).flush();
        calls.verify(orders).findHeaderById(ORDER_ID);
        calls.verify(items).findDetailsByOrderId(ORDER_ID);
        assertThat(item.getValue().getProductName()).isEqualTo("Gauze");
        assertThat(item.getValue().getUnitPrice()).isEqualTo(new BigDecimal("8.15"));
        assertThat(item.getValue().getQuantity()).isEqualTo(3);
        assertThat(product.getStockQuantity()).isZero();
        assertThat(result.version()).isEqualTo(1L);
        assertThat(result.totalAmount()).isEqualTo(new BigDecimal("24.45"));
    }

    @Test
    void updatesTheSameItemUsingCurrentCatalogPriceAndHistoricalProductName() {
        Order order = existingDraft();
        Product product = product(FIRST_PRODUCT_ID, "Historical Gauze", "4.25");
        OrderItem item = new OrderItem(order, product, 1, product.getUnitPrice());
        product.updateDetails("Renamed Gauze", new BigDecimal("6.50"), 0L);
        when(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(ITEM_ID, ORDER_ID)).thenReturn(Optional.of(item));
        when(products.findById(FIRST_PRODUCT_ID)).thenReturn(Optional.of(product));
        fakeHibernateVersionAdvance(order);
        stubDetail(order, "19.50");

        var result = itemService.update(ORDER_ID, ITEM_ID, orderItemRequest(FIRST_PRODUCT_ID, null));

        assertThat(item.getProductName()).isEqualTo("Historical Gauze");
        assertThat(item.getUnitPrice()).isEqualTo(new BigDecimal("6.50"));
        assertThat(item.getQuantity()).isEqualTo(3);
        assertThat(result.version()).isEqualTo(1L);
        verify(items, never()).existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(ORDER_ID, FIRST_PRODUCT_ID);
    }

    @Test
    void changesProductSnapshotAndKeepsAnExplicitPriceOverride() {
        Order order = existingDraft();
        Product first = product(FIRST_PRODUCT_ID, "Gauze", "4.25");
        Product replacement = product(SECOND_PRODUCT_ID, "Tape", "6.50");
        OrderItem item = new OrderItem(order, first, 1, first.getUnitPrice());
        when(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(ITEM_ID, ORDER_ID)).thenReturn(Optional.of(item));
        when(products.findById(SECOND_PRODUCT_ID)).thenReturn(Optional.of(replacement));
        fakeHibernateVersionAdvance(order);
        stubDetail(order, "3.69");

        itemService.update(ORDER_ID, ITEM_ID, orderItemRequest(SECOND_PRODUCT_ID, new BigDecimal("1.23")));

        assertThat(item.getProduct()).isSameAs(replacement);
        assertThat(item.getProductName()).isEqualTo("Tape");
        assertThat(item.getUnitPrice()).isEqualTo(new BigDecimal("1.23"));
        assertThat(replacement.getStockQuantity()).isZero();
    }

    @Test
    void removesTheLastItemAndReturnsTheNewVersionAndZeroTotal() {
        Order order = existingDraft();
        Product product = product(FIRST_PRODUCT_ID, "Gauze", "4.25");
        OrderItem item = new OrderItem(order, product, 1, product.getUnitPrice());
        when(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(ITEM_ID, ORDER_ID)).thenReturn(Optional.of(item));
        fakeHibernateVersionAdvance(order);
        stubDetail(order, "0.00");

        var result = itemService.remove(ORDER_ID, ITEM_ID, new VersionRequest(0L));

        assertThat(result.items()).isEmpty();
        assertThat(result.totalAmount()).isEqualTo(new BigDecimal("0.00"));
        assertThat(result.version()).isEqualTo(1L);
        var calls = inOrder(entityManager, items, orders);
        calls.verify(entityManager).lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        calls.verify(items).delete(item);
        calls.verify(orders).flush();
        calls.verify(orders).findHeaderById(ORDER_ID);
        verifyNoInteractions(products);
    }

    @Test
    void rejectsDuplicatesOnAddAndProductChangeBeforeAdvancingVersion() {
        Order order = existingDraft();
        Product first = product(FIRST_PRODUCT_ID, "Gauze", "4.25");
        Product duplicate = product(SECOND_PRODUCT_ID, "Tape", "6.50");
        OrderItem item = new OrderItem(order, first, 1, first.getUnitPrice());
        when(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(ITEM_ID, ORDER_ID)).thenReturn(Optional.of(item));
        when(products.findById(SECOND_PRODUCT_ID)).thenReturn(Optional.of(duplicate));
        when(items.existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(ORDER_ID, SECOND_PRODUCT_ID)).thenReturn(true);

        assertThatThrownBy(() -> itemService.add(ORDER_ID, orderItemRequest(SECOND_PRODUCT_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("already in order");
        assertThatThrownBy(() -> itemService.update(ORDER_ID, ITEM_ID, orderItemRequest(SECOND_PRODUCT_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("already in order");
        assertThat(item.getProduct()).isSameAs(first);
        verify(entityManager, never()).lock(any(), any());
        verify(orders, never()).flush();
    }

    @Test
    void rejectsItemsFromAnotherOrderAndStaleParentVersions() {
        Order order = existingDraft();
        assertThatThrownBy(() -> itemService.remove(ORDER_ID, ITEM_ID, new VersionRequest(0L)))
                .isInstanceOf(ResourceNotFoundException.class).hasMessageContaining("50");
        assertThatThrownBy(() -> itemService.update(ORDER_ID, ITEM_ID, orderItemRequest(FIRST_PRODUCT_ID, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        ReflectionTestUtils.setField(order, "version", 1L);

        assertThatThrownBy(() -> itemService.add(ORDER_ID, orderItemRequest(FIRST_PRODUCT_ID, null)))
                .isInstanceOf(VersionConflictException.class).hasMessageContaining("version 1");
        assertThatThrownBy(() -> orderService.delete(ORDER_ID, new VersionRequest(0L)))
                .isInstanceOf(VersionConflictException.class);
        verify(entityManager, never()).lock(any(), any());
        verifyNoInteractions(products, history);
    }

    @Test
    void copiesIndependentItemsWithCurrentNamesAndSourcePrices() {
        Order source = existingDraft();
        Customer customer = source.getCustomer();
        customer.updateDetails("Current clinic", "new@example.com", null, "New address");
        Product first = product(FIRST_PRODUCT_ID, "Old Gauze", "20.00");
        Product second = product(SECOND_PRODUCT_ID, "Old Tape", "30.00");
        var firstSourceItem = new OrderItem(source, first, 2, new BigDecimal("4.25"));
        var secondSourceItem = new OrderItem(source, second, 5, new BigDecimal("2.20"));
        ReflectionTestUtils.setField(firstSourceItem, "id", ITEM_ID);
        ReflectionTestUtils.setField(secondSourceItem, "id", ITEM_ID + 1);
        first.updateDetails("Current Gauze", first.getUnitPrice(), 0L);
        second.updateDetails("Current Tape", second.getUnitPrice(), 0L);
        ReflectionTestUtils.setField(source, "status", OrderStatus.CONFIRMED);
        ReflectionTestUtils.setField(source, "confirmedAt", TIME);
        when(customers.findById(CUSTOMER_ID)).thenReturn(Optional.of(customer));
        when(items.findCopySourceItems(ORDER_ID)).thenReturn(List.of(firstSourceItem, secondSourceItem));
        stubsForNewDraft(42L, "19.50");

        var result = orderService.copy(ORDER_ID, new OrderRequests.Copy(DATE.plusDays(2)));

        var orderCaptor = ArgumentCaptor.forClass(Order.class);
        verify(orders).save(orderCaptor.capture());
        Order copied = orderCaptor.getValue();
        assertThat(copied).isNotSameAs(source);
        assertThat(result.orderNumber()).isEqualTo("ORD-000042");
        assertThat(result.status()).isEqualTo(OrderStatus.DRAFT);
        assertThat(result.orderDate()).isEqualTo(DATE.plusDays(2));
        assertThat(result.customerName()).isEqualTo("Current clinic");
        assertThat(result.confirmedAt()).isNull();
        assertThat(copied.getNote()).isEqualTo("Original note");
        assertThat(copied.getDeletedAt()).isNull();
        assertThat(source.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(source.getCustomerName()).isEqualTo("Original clinic");
        assertThat(source.getVersion()).isZero();
        assertThat(firstSourceItem.getProductName()).isEqualTo("Old Gauze");
        assertThat(secondSourceItem.getProductName()).isEqualTo("Old Tape");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<OrderItem>> itemsCaptor = ArgumentCaptor.forClass(Iterable.class);
        verify(items).saveAll(itemsCaptor.capture());
        assertThat(itemsCaptor.getValue()).satisfiesExactly(
                item -> assertCopiedItem(item, copied, first, "Current Gauze", 2, "4.25"),
                item -> assertCopiedItem(item, copied, second, "Current Tape", 5, "2.20"));

        var event = ArgumentCaptor.forClass(OrderStatusHistory.class);
        verify(history).save(event.capture());
        assertInitialHistory(event.getValue(), copied);
        verifyNoInteractions(products);
        verify(entityManager, never()).lock(any(), any());
    }

    @Test
    void rejectsArchivedCustomersAndProductsIncludingWhenCopying() {
        Order source = existingDraft();
        Customer archivedCustomer = customer(8L, "Archived Clinic");
        archivedCustomer.archive(TIME);
        when(customers.findById(8L)).thenReturn(Optional.of(archivedCustomer));

        assertThatThrownBy(() -> orderService.create(new OrderRequests.Create(8L, DATE, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("Customer with ID 8 is archived");
        assertThatThrownBy(() -> orderService.update(ORDER_ID, new OrderRequests.Update(8L, DATE, null, 0L)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("archived");
        when(customers.findById(CUSTOMER_ID)).thenReturn(Optional.of(archivedCustomer));
        assertThatThrownBy(() -> orderService.copy(ORDER_ID, new OrderRequests.Copy(DATE)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("archived");

        Product archivedProduct = product(FIRST_PRODUCT_ID, "Old product", "4.25");
        archivedProduct.archive(TIME);
        when(products.findById(FIRST_PRODUCT_ID)).thenReturn(Optional.of(archivedProduct));
        when(customers.findById(CUSTOMER_ID)).thenReturn(Optional.of(source.getCustomer()));
        when(items.findCopySourceItems(ORDER_ID))
                .thenReturn(List.of(new OrderItem(source, archivedProduct, 1, new BigDecimal("4.25"))));

        assertThatThrownBy(() -> itemService.add(ORDER_ID, orderItemRequest(FIRST_PRODUCT_ID, null)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("Product with ID 12 is archived");
        assertThatThrownBy(() -> orderService.copy(ORDER_ID, new OrderRequests.Copy(DATE)))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("Product with ID 12 is archived");
        verify(orders, never()).save(any());
        verify(items, never()).saveAll(any());
        verifyNoInteractions(history);
    }

    @Test
    void rejectsInvalidPriceAndQuantityBeforeAccessingRepositories() {
        var invalid = new OrderItemRequests.Save(FIRST_PRODUCT_ID, 0, new BigDecimal("1.001"), 0L);

        assertThatThrownBy(() -> itemService.add(ORDER_ID, invalid)).isInstanceOf(ConstraintViolationException.class);
        verifyNoInteractions(orders, items, products);
    }

    @Test
    void translatesOptimisticFailuresDuringForcedIncrementAndFlush() {
        Order order = existingDraft();
        Product product = product(FIRST_PRODUCT_ID, "Gauze", "4.25");
        when(products.findById(FIRST_PRODUCT_ID)).thenReturn(Optional.of(product));
        doThrow(new OptimisticLockException("Conflicting version")).when(entityManager)
                .lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);

        assertThatThrownBy(() -> itemService.add(ORDER_ID, orderItemRequest(FIRST_PRODUCT_ID, null)))
                .isInstanceOf(VersionConflictException.class).hasCauseInstanceOf(OptimisticLockException.class);
        verify(items, never()).save(any());

        doThrow(new OptimisticLockingFailureException("Conflicting write")).when(orders).flush();
        assertThatThrownBy(() -> orderService.delete(ORDER_ID, new VersionRequest(0L)))
                .isInstanceOf(VersionConflictException.class).hasCauseInstanceOf(OptimisticLockingFailureException.class);
    }

    private Order existingDraft() {
        var order = new Order(customer(CUSTOMER_ID, "Original clinic"), DATE, "Original note");
        applyGeneratedOrderFields(order, ORDER_ID);
        when(orders.findLockedByIdAndDeletedAtIsNull(ORDER_ID)).thenReturn(Optional.of(order));
        return order;
    }

    private void stubsForNewDraft(long orderId, String total) {
        when(orders.save(any(Order.class))).thenAnswer(invocation -> {
            Order draft = invocation.getArgument(0);
            applyGeneratedOrderFields(draft, orderId);
            stubDetail(draft, total);
            return draft;
        });
    }

    private void stubDetail(Order order, String orderTotal, OrderItemDetail... details) {
        OrderHeader header = mock(OrderHeader.class);
        when(header.getId()).thenReturn(order.getId());
        when(header.getOrderNumber()).thenAnswer(invocation -> order.getOrderNumber());
        when(header.getOrderDate()).thenAnswer(invocation -> order.getOrderDate());
        when(header.getCustomerName()).thenAnswer(invocation -> order.getCustomerName());
        when(header.getCustomerEmail()).thenAnswer(invocation -> order.getCustomerEmail());
        when(header.getCustomerBillingAddress()).thenAnswer(invocation -> order.getCustomerBillingAddress());
        when(header.getStatus()).thenAnswer(invocation -> order.getStatus());
        when(header.getNote()).thenAnswer(invocation -> order.getNote());
        when(header.getCurrencyCode()).thenReturn(order.getCurrencyCode());
        when(header.getConfirmedAt()).thenAnswer(invocation -> order.getConfirmedAt());
        when(header.getTotalAmount()).thenReturn(new BigDecimal(orderTotal));
        when(header.getVersion()).thenAnswer(invocation -> order.getVersion());
        when(orders.findHeaderById(order.getId())).thenReturn(Optional.of(header));
        when(items.findDetailsByOrderId(order.getId())).thenReturn(List.of(details));
    }

    private void fakeHibernateVersionAdvance(Order order) {
        doAnswer(invocation -> {
            ReflectionTestUtils.setField(order, "version", order.getVersion() + 1L);
            return null;
        }).when(entityManager).lock(order, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }

    private static void applyGeneratedOrderFields(Order order, long id) {
        ReflectionTestUtils.setField(order, "id", id);
        ReflectionTestUtils.setField(order, "orderNumber", "ORD-%06d".formatted(id));
        ReflectionTestUtils.setField(order, "createdAt", TIME);
        ReflectionTestUtils.setField(order, "updatedAt", TIME);
    }

    private static Customer customer(long id, String name) {
        var customer = new Customer(name, "customer@example.com", null, "Billing address");
        ReflectionTestUtils.setField(customer, "id", id);
        return customer;
    }

    private static Product product(long id, String name, String unitPrice) {
        var product = new Product(name, new BigDecimal(unitPrice), 0L, 0L);
        ReflectionTestUtils.setField(product, "id", id);
        return product;
    }

    private static OrderItemRequests.Save orderItemRequest(long productId, BigDecimal price) {
        return new OrderItemRequests.Save(productId, 3, price, 0L);
    }

    private static OrderItemDetail itemProjection(long productId, int quantity, String unitPrice, String lineTotal) {
        OrderItemDetail item = mock(OrderItemDetail.class);
        when(item.getProductId()).thenReturn(productId);
        when(item.getQuantity()).thenReturn(quantity);
        when(item.getUnitPrice()).thenReturn(new BigDecimal(unitPrice));
        when(item.getLineTotal()).thenReturn(new BigDecimal(lineTotal));
        return item;
    }

    private static void assertInitialHistory(OrderStatusHistory history, Order order) {
        assertThat(history.getOrder()).isSameAs(order);
        assertThat(history.getFromStatus()).isNull();
        assertThat(history.getToStatus()).isEqualTo(OrderStatus.DRAFT);
        assertThat(history.getChangedAt()).isNull();
    }

    private static void assertCopiedItem(OrderItem item, Order order, Product product, String name, int quantity,
                                         String price) {
        assertThat(item.getId()).isNull();
        assertThat(item.getOrder()).isSameAs(order);
        assertThat(item.getProduct()).isSameAs(product);
        assertThat(item.getProductName()).isEqualTo(name);
        assertThat(item.getQuantity()).isEqualTo(quantity);
        assertThat(item.getUnitPrice()).isEqualTo(new BigDecimal(price));
    }
}
