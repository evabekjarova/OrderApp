package com.orderapp.initialization;

import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.dto.response.product.ProductResponses;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.service.CustomerService;
import com.orderapp.service.OrderItemService;
import com.orderapp.service.OrderService;
import com.orderapp.service.OrderStatusService;
import com.orderapp.service.ProductService;
import com.orderapp.service.StockMovementService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
@Profile("demo & !test")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);
    private static final String ADJUSTMENT_REASON = "DEMO-P25 | Cycle count found nine damaged dressings.";
    private static final StockMovementSearch MOVEMENTS = new StockMovementSearch(null, null, null,
            StockMovementSearch.SortField.ID, PageOptions.Direction.DESC, null);

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final CustomerService customers;
    private final ProductService products;
    private final OrderService orders;
    private final OrderItemService items;
    private final OrderStatusService statuses;
    private final StockMovementService movements;

    public DemoDataInitializer(DataSource dataSource, JdbcTemplate jdbc, CustomerService customers,
                               ProductService products, OrderService orders, OrderItemService items,
                               OrderStatusService statuses, StockMovementService movements) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.customers = customers;
        this.products = products;
        this.orders = orders;
        this.items = items;
        this.statuses = statuses;
        this.movements = movements;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("Demo data initialization started.");
        try (var connection = dataSource.getConnection()) {
            DemoDatabase.verify(connection);
            log.info("Verified the local OrderAppDB database.");
            connection.setAutoCommit(false);
            try {
                DemoDatabase.lock(connection);
                seed();
            } finally {
                connection.rollback();
            }
        } catch (SQLException failure) {
            log.error("Demo data initialization failed during a database safety check ({})",
                    failure.getClass().getSimpleName());
            throw new IllegalStateException("Demo data initialization could not verify or lock the local database.");
        } catch (RuntimeException failure) {
            log.error("Demo data initialization failed ({})", failure.getClass().getSimpleName());
            throw failure;
        }
        log.info("Demo data initialization completed.");
    }

    private void seed() {
        var catalogCustomers = new ArrayList<CustomerResponses.Detail>();
        int reusedCustomers = 0;
        for (var request : DemoData.CUSTOMERS) {
            String marker = DemoData.marker("C", catalogCustomers.size() + 1);
            Long id = existingId(marker, jdbc.queryForList(
                    "SELECT id FROM dbo.customers WHERE name LIKE ? OR email = ?", Long.class,
                    marker + "%", request.email()));
            catalogCustomers.add(id == null ? customers.create(request) : existingCustomer(id, request, marker));
            reusedCustomers += id == null ? 0 : 1;
        }
        logCounts("customers", catalogCustomers.size(), reusedCustomers);

        var catalogProducts = new ArrayList<ProductResponses.Detail>();
        int reusedProducts = 0;
        for (var request : DemoData.PRODUCTS) {
            String marker = DemoData.marker("P", catalogProducts.size() + 1);
            Long id = existingId(marker, jdbc.queryForList(
                    "SELECT id FROM dbo.products WHERE name LIKE ?", Long.class, marker + "%"));
            catalogProducts.add(id == null ? products.create(request) : existingProduct(id, request, marker));
            reusedProducts += id == null ? 0 : 1;
        }
        logCounts("products", catalogProducts.size(), reusedProducts);
        seedInventory(catalogProducts.get(23), catalogProducts.get(24));

        int reusedOrders = 0;
        for (var plan : DemoData.ORDERS) {
            Long id = existingId(plan.marker(), jdbc.queryForList(
                    "SELECT id FROM dbo.orders WHERE note LIKE ?", Long.class, plan.marker() + "%"));
            seedOrder(plan, id, catalogCustomers.get(plan.customer() - 1), catalogProducts);
            reusedOrders += id == null ? 0 : 1;
        }
        logCounts("orders", DemoData.ORDERS.size(), reusedOrders);
        log.info("Demo inventory operations completed, including order workflow movements.");
    }

    private static void logCounts(String entity, int total, int reused) {
        log.info("Demo {} created: {}, existing records reused: {}.", entity, total - reused, reused);
    }

    private static Long existingId(String marker, List<Long> matches) {
        require(matches.size() <= 1, marker);
        return matches.isEmpty() ? null : matches.getFirst();
    }

    private CustomerResponses.Detail existingCustomer(long id, CustomerRequests.Create request, String marker) {
        var current = customers.getById(id);
        require(current.archivedAt() == null && request.name().equals(current.name())
                && request.email().equals(current.email()) && request.phone().equals(current.phone())
                && request.billingAddress().equals(current.billingAddress()), marker);
        return current;
    }

    private ProductResponses.Detail existingProduct(long id, ProductRequests.Create request, String marker) {
        var current = products.getById(id);
        require(current.archivedAt() == null && request.name().equals(current.name())
                && request.lowStockThreshold() == current.lowStockThreshold()
                && request.unitPrice().compareTo(current.unitPrice()) == 0, marker);
        return current;
    }

    private void seedInventory(ProductResponses.Detail eyePads, ProductResponses.Detail heelDressings) {
        // These two products are reserved for inventory examples and are absent from all demo orders.
        var restock = movements.getProductHistory(eyePads.id(), MOVEMENTS).content();
        if (restock.isEmpty() && eyePads.stockQuantity() == 0) {
            products.restock(eyePads.id(), new ProductRequests.Restock(6L, eyePads.version()));
        } else {
            require(restock.size() == 1 && eyePads.stockQuantity() == 6
                    && restock.getFirst().movementType() == StockMovementType.RESTOCK
                    && restock.getFirst().balanceBefore() == 0 && restock.getFirst().quantityDelta() == 6, "DEMO-P24");
        }

        var adjustments = movements.getProductHistory(heelDressings.id(), MOVEMENTS).content();
        require(!adjustments.isEmpty() && adjustments.getLast().movementType() == StockMovementType.INITIAL_STOCK
                && adjustments.getLast().balanceAfter() == 12, "DEMO-P25");
        if (adjustments.size() == 1 && heelDressings.stockQuantity() == 12) {
            products.adjustStock(heelDressings.id(),
                    new ProductRequests.AdjustStock(-9L, ADJUSTMENT_REASON, heelDressings.version()));
        } else {
            require(adjustments.size() == 2 && heelDressings.stockQuantity() == 3
                    && adjustments.getFirst().movementType() == StockMovementType.ADJUSTMENT
                    && adjustments.getFirst().quantityDelta() == -9
                    && ADJUSTMENT_REASON.equals(adjustments.getFirst().reason()), "DEMO-P25");
        }
    }

    private void seedOrder(DemoData.Order plan, Long id, CustomerResponses.Detail customer,
                           List<ProductResponses.Detail> catalog) {
        var order = id == null ? orders.create(new OrderRequests.Create(customer.id(), plan.date(), plan.note()))
                : existingOrder(id, plan, customer);
        var history = statuses.getHistory(order.id());
        var path = plan.path();
        require(!history.isEmpty() && history.size() <= path.size()
                && order.status() == path.get(history.size() - 1), plan.marker());
        for (int step = 0; step < history.size(); step++) {
            var event = history.get(step);
            require(event.toStatus() == path.get(step) && event.fromStatus() == (step == 0 ? null : path.get(step - 1))
                    && Objects.equals(event.reason(), reason(plan, path.get(step))), plan.marker());
        }

        for (var line : order.items()) {
            require(plan.lines().stream().anyMatch(expected -> matches(line, expected, catalog)), plan.marker());
        }
        if (order.status() == OrderStatus.DRAFT) {
            for (var line : plan.lines()) {
                if (order.items().stream().noneMatch(existing -> matches(existing, line, catalog))) {
                    long productId = catalog.get(line.product() - 1).id();
                    order = items.add(order.id(), new OrderItemRequests.Save(productId, line.quantity(), null,
                            order.version()));
                }
            }
        }
        require(order.items().size() == plan.lines().size(), plan.marker());
        for (int step = history.size(); step < path.size(); step++) {
            var target = path.get(step);
            order = statuses.changeStatus(order.id(),
                    new OrderRequests.ChangeStatus(target, order.version(), reason(plan, target)));
        }
    }

    private OrderResponses.Detail existingOrder(long id, DemoData.Order plan, CustomerResponses.Detail customer) {
        final OrderResponses.Detail current;
        try {
            current = orders.getById(id);
        } catch (ResourceNotFoundException failure) {
            throw new IllegalStateException("Demo record is unavailable for " + plan.marker().strip());
        }
        require(customer.id().equals(current.customerId()) && plan.date().equals(current.orderDate())
                && plan.note().equals(current.note()) && customer.name().equals(current.customerName())
                && customer.email().equals(current.customerEmail())
                && customer.billingAddress().equals(current.customerBillingAddress()), plan.marker());
        return current;
    }

    private static boolean matches(OrderResponses.Item item, DemoData.Line expected,
                                   List<ProductResponses.Detail> catalog) {
        var product = catalog.get(expected.product() - 1);
        return product.id().equals(item.productId()) && product.name().equals(item.productName())
                && expected.quantity() == item.quantity() && product.unitPrice().compareTo(item.unitPrice()) == 0;
    }

    private static String reason(DemoData.Order plan, OrderStatus target) {
        return target == OrderStatus.CANCELLED ? plan.marker() + plan.cancellation() : null;
    }

    private static void require(boolean valid, String marker) {
        if (!valid) {
            throw new IllegalStateException("Demo record differs from the seed plan for " + marker.strip());
        }
    }
}
