package com.orderapp.initialization;

import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.dto.response.inventory.StockMovementResponse;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.dto.response.product.ProductResponses;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.service.CustomerService;
import com.orderapp.service.OrderItemService;
import com.orderapp.service.OrderService;
import com.orderapp.service.OrderStatusService;
import com.orderapp.service.ProductService;
import com.orderapp.service.StockMovementService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DemoDataInitializerTest {

    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final Statement statement = mock(Statement.class);
    private final ResultSet target = mock(ResultSet.class);
    private final ResultSet lock = mock(ResultSet.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CustomerService customers = mock(CustomerService.class);
    private final ProductService products = mock(ProductService.class);
    private final OrderService orders = mock(OrderService.class);
    private final OrderItemService items = mock(OrderItemService.class);
    private final OrderStatusService statuses = mock(OrderStatusService.class);
    private final StockMovementService movements = mock(StockMovementService.class);
    private final DemoDataInitializer initializer = new DemoDataInitializer(dataSource, jdbc, customers, products,
            orders, items, statuses, movements);

    private final Map<Long, CustomerResponses.Detail> customerRows = new HashMap<>();
    private final Map<Long, ProductResponses.Detail> productRows = new HashMap<>();
    private final Map<Long, OrderResponses.Detail> orderRows = new HashMap<>();
    private final Map<Long, List<OrderResponses.StatusHistoryEntry>> histories = new HashMap<>();
    private final Map<Long, List<StockMovementResponse>> productHistories = new HashMap<>();
    private long nextId = 500L;
    private boolean interruptBeforeProcessing;
    private boolean interruptOnSecondItem;

    @BeforeEach
    void sqlSafetyChecks() throws Exception {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.createStatement()).thenReturn(statement);
        when(statement.executeQuery(contains("DB_NAME()"))).thenReturn(target);
        when(statement.executeQuery(contains("sp_getapplock"))).thenReturn(lock);
        when(target.next()).thenReturn(true);
        when(target.getString(1)).thenReturn("OrderAppDB");
        when(target.getString(2)).thenReturn("127.0.0.1");
        when(target.getString(3)).thenReturn("127.0.0.1");
        when(lock.next()).thenReturn(true);
        when(lock.getInt(1)).thenReturn(0);
    }

    @Test
    void requiresDemoProfileAndExcludesTestProfileEvenWhenDemoIsActive() {
        var context = new ApplicationContextRunner().withUserConfiguration(DemoDataInitializer.class, DemoDatabase.class)
                .withBean(DataSource.class, () -> dataSource).withBean(JdbcTemplate.class, () -> jdbc)
                .withBean(CustomerService.class, () -> customers).withBean(ProductService.class, () -> products)
                .withBean(OrderService.class, () -> orders).withBean(OrderItemService.class, () -> items)
                .withBean(OrderStatusService.class, () -> statuses).withBean(StockMovementService.class, () -> movements);
        context.run(result -> assertThat(result).doesNotHaveBean(DemoDataInitializer.class));
        context.withPropertyValues("spring.profiles.active=demo,test")
                .run(result -> assertThat(result).doesNotHaveBean(DemoDataInitializer.class));
        context.withPropertyValues("spring.profiles.active=demo")
                .run(result -> assertThat(result).hasSingleBean(DemoDataInitializer.class));
        verifyNoInteractions(dataSource);
    }

    @Test
    void rejectsAnUnexpectedDatabaseOrNetworkAddressBeforeLockingOrWriting() throws Exception {
        when(target.getString(1)).thenReturn("OrderAppRepositoryTestDB");
        assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("requires OrderAppDB");
        when(target.getString(1)).thenReturn("OrderAppDB");
        when(target.getString(2)).thenReturn("192.0.2.1");
        assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("loopback");
        verify(statement, never()).executeQuery(contains("sp_getapplock"));
        verifyNoInteractions(jdbc, customers, products, orders, items, statuses, movements);
    }

    @Test
    void stopsWhenAnotherSeederOwnsTheDatabaseLock() throws Exception {
        when(lock.getInt(1)).thenReturn(-1);
        assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("demo data lock");
        verify(connection).rollback();
        verifyNoInteractions(jdbc, customers, products, orders, items, statuses, movements);
    }

    @Test
    void stopsWhenMultipleRecordsClaimTheSameDemoMarker() {
        when(jdbc.queryForList(contains("dbo.customers"), eq(Long.class), any(), any()))
                .thenReturn(List.of(41L, 59L));
        assertThatThrownBy(() -> initializer.run(null)).hasMessageContaining("DEMO-C01");
        verifyNoInteractions(customers, products, orders, items, statuses, movements);
    }

    @Test
    void catalogSupportsEveryConfirmationAndRetainsAnExplicitZeroStockProduct() {
        long[] stock = DemoData.PRODUCTS.stream().mapToLong(ProductRequests.Create::initialStock).toArray();
        for (var order : DemoData.ORDERS) {
            if (order.path().contains(OrderStatus.CONFIRMED)) {
                for (var line : order.lines()) {
                    stock[line.product() - 1] -= line.quantity();
                    assertThat(stock[line.product() - 1]).isNotNegative();
                }
            }
        }
        assertThat(stock[22]).isZero();
        assertThat(stock[23]).isZero();
        assertThat(stock[24]).isEqualTo(12);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void resumesFromCommittedStepsThenRunsAgainWithoutWrites(boolean interruptDuringItems) {
        mockPersistedServiceResponses();
        interruptOnSecondItem = interruptDuringItems;
        interruptBeforeProcessing = !interruptDuringItems;
        assertThatThrownBy(() -> initializer.run(null)).hasMessage("Simulated interruption");
        if (interruptDuringItems) {
            assertThat(orderRows.values()).singleElement().satisfies(order -> assertThat(order.items()).hasSize(1));
        } else {
            assertThat(orderRows.values()).anyMatch(order -> order.note().startsWith("DEMO-O10 | ")
                    && order.status() == OrderStatus.CONFIRMED);
            assertThat(orderRows).hasSize(10);
        }

        initializer.run(null);
        assertThat(customerRows).hasSize(10);
        assertThat(productRows).hasSize(25);
        assertThat(orderRows).hasSize(20);
        assertThat(orderRows.values().stream().collect(groupingBy(OrderResponses.Detail::status, counting())))
                .containsExactlyInAnyOrderEntriesOf(Map.of(OrderStatus.DRAFT, 5L, OrderStatus.CONFIRMED, 4L,
                        OrderStatus.PROCESSING, 3L, OrderStatus.SHIPPED, 3L, OrderStatus.DELIVERED, 3L,
                        OrderStatus.CANCELLED, 2L));
        assertThat(orderRows.values()).allSatisfy(order -> {
            assertThat(order.items()).hasSizeBetween(2, 5);
            assertThat(order.customerEmail()).matches("orderapp-demo-c[0-9]{2}@example\\.com");
        });
        assertThat(histories.values()).anySatisfy(events -> assertThat(events)
                .extracting(OrderResponses.StatusHistoryEntry::toStatus)
                .containsExactly(OrderStatus.DRAFT, OrderStatus.CANCELLED));
        assertThat(histories.values()).anySatisfy(events -> assertThat(events)
                .extracting(OrderResponses.StatusHistoryEntry::toStatus)
                .containsExactly(OrderStatus.DRAFT, OrderStatus.CONFIRMED, OrderStatus.CANCELLED));
        verify(products, times(1)).restock(anyLong(), any());
        verify(products, times(1)).adjustStock(anyLong(), any());

        clearInvocations(customers, products, orders, items, statuses);
        initializer.run(null);
        verify(customers, never()).create(any());
        verify(products, never()).create(any());
        verify(products, never()).restock(anyLong(), any());
        verify(products, never()).adjustStock(anyLong(), any());
        verify(orders, never()).create(any());
        verifyNoInteractions(items);
        verify(statuses, never()).changeStatus(anyLong(), any());
    }

    private void mockPersistedServiceResponses() {
        when(jdbc.queryForList(contains("dbo.customers"), eq(Long.class), any(), any()))
                .thenAnswer(call -> ids(customerRows, CustomerResponses.Detail::name, call.getArgument(2)));
        when(jdbc.queryForList(contains("dbo.products"), eq(Long.class), any()))
                .thenAnswer(call -> ids(productRows, ProductResponses.Detail::name, call.getArgument(2)));
        when(jdbc.queryForList(contains("dbo.orders"), eq(Long.class), any()))
                .thenAnswer(call -> ids(orderRows, OrderResponses.Detail::note, call.getArgument(2)));
        when(customers.create(any())).thenAnswer(call -> {
            var request = call.<CustomerRequests.Create>getArgument(0);
            long id = nextId++;
            var customer = new CustomerResponses.Detail(id, "CUS-" + id, request.name(), request.email(), request.phone(),
                    request.billingAddress(), null, null, null, 0);
            customerRows.put(id, customer);
            return customer;
        });
        when(customers.getById(anyLong())).thenAnswer(call -> customerRows.get(call.<Long>getArgument(0)));
        when(products.create(any())).thenAnswer(call -> {
            var request = call.<ProductRequests.Create>getArgument(0);
            long id = nextId++;
            var product = new ProductResponses.Detail(id, "PRD-" + id, request.name(), request.unitPrice(),
                    request.initialStock(), request.lowStockThreshold(), null, null, null, 0);
            productRows.put(id, product);
            if (product.stockQuantity() > 0) {
                recordStock(product, StockMovementType.INITIAL_STOCK, product.stockQuantity(), 0, null);
            }
            return product;
        });
        when(products.getById(anyLong())).thenAnswer(call -> productRows.get(call.<Long>getArgument(0)));
        when(products.restock(anyLong(), any())).thenAnswer(call -> {
            var request = call.<ProductRequests.Restock>getArgument(1);
            return moveStock(call.getArgument(0), request.expectedVersion(), request.quantity(), StockMovementType.RESTOCK, null);
        });
        when(products.adjustStock(anyLong(), any())).thenAnswer(call -> {
            var request = call.<ProductRequests.AdjustStock>getArgument(1);
            return moveStock(call.getArgument(0), request.expectedVersion(), request.quantityDelta(),
                    StockMovementType.ADJUSTMENT, request.reason());
        });
        when(movements.getProductHistory(anyLong(), any(StockMovementSearch.class))).thenAnswer(call -> {
            var history = productHistories.getOrDefault(call.<Long>getArgument(0), List.of());
            return new PageResponse<>(history, 0, 20, history.size(), 1);
        });
        when(orders.create(any())).thenAnswer(call -> {
            var request = call.<OrderRequests.Create>getArgument(0);
            var customer = customerRows.get(request.customerId());
            long id = nextId++;
            var order = new OrderResponses.Detail(id, "ORD-" + id, request.orderDate(), customer.id(), customer.name(),
                    customer.email(), customer.billingAddress(), OrderStatus.DRAFT, request.note(), "EUR",
                    null, null, null, List.of(), BigDecimal.ZERO, 0);
            orderRows.put(id, order);
            histories.put(id, new ArrayList<>(List.of(new OrderResponses.StatusHistoryEntry(nextId++, id, null,
                    OrderStatus.DRAFT, null, null))));
            return order;
        });
        when(orders.getById(anyLong())).thenAnswer(call -> orderRows.get(call.<Long>getArgument(0)));
        when(items.add(anyLong(), any())).thenAnswer(call -> {
            var order = orderRows.get(call.<Long>getArgument(0));
            var request = call.<OrderItemRequests.Save>getArgument(1);
            var product = productRows.get(request.productId());
            assertThat(request.expectedOrderVersion()).isEqualTo(order.version());
            assertThat(order.status()).isEqualTo(OrderStatus.DRAFT);
            var lines = new ArrayList<>(order.items());
            if (interruptOnSecondItem && lines.size() == 1) {
                interruptOnSecondItem = false;
                throw new IllegalStateException("Simulated interruption");
            }
            assertThat(lines).noneMatch(line -> line.productId().equals(product.id()));
            lines.add(new OrderResponses.Item(nextId++, product.id(), product.name(), request.quantity(),
                    product.unitPrice(), product.unitPrice().multiply(BigDecimal.valueOf(request.quantity()))));
            return saveOrder(order, lines, order.status());
        });
        when(statuses.getHistory(anyLong())).thenAnswer(call -> List.copyOf(histories.get(call.<Long>getArgument(0))));
        when(statuses.changeStatus(anyLong(), any())).thenAnswer(call -> {
            var order = orderRows.get(call.<Long>getArgument(0));
            var request = call.<OrderRequests.ChangeStatus>getArgument(1);
            assertThat(request.expectedVersion()).isEqualTo(order.version());
            assertThat(order.status().canTransitionTo(request.targetStatus())).isTrue();
            if (interruptBeforeProcessing && request.targetStatus() == OrderStatus.PROCESSING) {
                interruptBeforeProcessing = false;
                throw new IllegalStateException("Simulated interruption");
            }
            histories.get(order.id()).add(new OrderResponses.StatusHistoryEntry(nextId++, order.id(), order.status(),
                    request.targetStatus(), request.reason(), null));
            return saveOrder(order, order.items(), request.targetStatus());
        });
    }

    private static <T> List<Long> ids(Map<Long, T> rows, Function<T, String> field, String pattern) {
        String prefix = pattern.substring(0, pattern.length() - 1);
        return rows.entrySet().stream().filter(entry -> field.apply(entry.getValue()).startsWith(prefix))
                .map(Map.Entry::getKey).toList();
    }

    private ProductResponses.Detail moveStock(long id, long version, long delta, StockMovementType type, String reason) {
        var before = productRows.get(id);
        assertThat(version).isEqualTo(before.version());
        var after = new ProductResponses.Detail(id, before.productNumber(), before.name(), before.unitPrice(),
                before.stockQuantity() + delta, before.lowStockThreshold(), null, null, null, version + 1);
        productRows.put(id, after);
        recordStock(after, type, delta, before.stockQuantity(), reason);
        return after;
    }

    private void recordStock(ProductResponses.Detail product, StockMovementType type, long delta, long before, String reason) {
        productHistories.computeIfAbsent(product.id(), ignored -> new ArrayList<>()).addFirst(
                new StockMovementResponse(nextId++, product.id(), null, type, delta, before, product.stockQuantity(),
                        reason, null));
    }

    private OrderResponses.Detail saveOrder(OrderResponses.Detail before, List<OrderResponses.Item> lines, OrderStatus status) {
        var after = new OrderResponses.Detail(before.id(), before.orderNumber(), before.orderDate(), before.customerId(),
                before.customerName(), before.customerEmail(), before.customerBillingAddress(), status, before.note(),
                before.currencyCode(), null, null, null, lines, BigDecimal.ZERO, before.version() + 1);
        orderRows.put(after.id(), after);
        return after;
    }
}
