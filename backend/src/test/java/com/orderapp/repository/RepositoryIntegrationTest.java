package com.orderapp.repository;

import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.Product;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.repository.projection.CustomerSelection;
import com.orderapp.repository.projection.OrderItemDetail;
import com.orderapp.repository.projection.OrderSummary;
import com.orderapp.repository.projection.ProductSelection;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(RepositorySqlServerTestConfiguration.class)
@EnabledIfEnvironmentVariable(named = "ORDERAPP_RUN_REPOSITORY_TESTS", matches = "true")
@Transactional
class RepositoryIntegrationTest {

    private static final LocalDateTime FIXTURE_TIME = LocalDateTime.of(2024, 1, 1, 0, 0);

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private CustomerRepository customers;

    @Autowired
    private ProductRepository products;

    @Autowired
    private OrderRepository orders;

    @Autowired
    private OrderItemRepository items;

    @Test
    void searchesCustomerFieldsAndSeparatesArchivedRecords() {
        long active = insertCustomer("North%_[ Clinic", "team@north.example", "555-4172", null);
        long archived = insertCustomer("North Archived", null, null, FIXTURE_TIME);
        String number = customers.findById(active).orElseThrow().getCustomerNumber();

        assertThat(customers.findByCustomerNumber(number)).map(Customer::getId).contains(active);
        assertThat(customers.search("TEAM@NORTH", false, Pageable.unpaged()).getContent())
                .extracting(Customer::getId).containsExactly(active);
        assertThat(customers.search("4172", false, Pageable.unpaged()).getContent())
                .extracting(Customer::getId).containsExactly(active);
        assertThat(customers.search(number, false, Pageable.unpaged()).getContent())
                .extracting(Customer::getId).containsExactly(active);
        assertThat(customers.search("%_[", null, Pageable.unpaged()).getContent())
                .extracting(Customer::getId).containsExactly(active);
        assertThat(customers.search("North", true, Pageable.unpaged()).getContent())
                .extracting(Customer::getId).containsExactly(archived);
        assertThat(customers.selectActiveCustomers("north", PageRequest.of(0, 5)).getContent())
                .extracting(CustomerSelection::getId).containsExactly(active);
    }

    @Test
    void searchesProductsAndSelectsOnlyActiveLowStockRecords() {
        long active = insertProduct("Sterile gauze", 3, 3, null);
        long archived = insertProduct("Sterile archived", 0, 3, FIXTURE_TIME);
        long aboveThreshold = insertProduct("Sterile tape", 4, 3, null);
        String number = products.findById(active).orElseThrow().getProductNumber();

        assertThat(products.findByProductNumber(number)).map(Product::getId).contains(active);
        assertThat(products.search(number, false, Pageable.unpaged()).getContent())
                .extracting(Product::getId).containsExactly(active);
        assertThat(products.search("sterile", true, Pageable.unpaged()).getContent())
                .extracting(Product::getId).containsExactly(archived);
        assertThat(products.search("sterile", null, PageRequest.of(0, 10, Sort.by("name"))).getContent())
                .extracting(Product::getId).containsExactly(archived, active, aboveThreshold);
        assertThat(products.selectActiveProducts("sterile", PageRequest.of(0, 5)).getContent())
                .extracting(ProductSelection::getId).containsExactly(active, aboveThreshold);
        assertThat(products.findLowStock(Pageable.unpaged()).getContent())
                .extracting(Product::getId).contains(active).doesNotContain(archived, aboveThreshold);
    }

    @Test
    void filtersAndPagesOneRowPerOrderWithStableAggregateSorting() {
        long customer = insertCustomer("MediClinic", null, null, null);
        long otherCustomer = insertCustomer("Other Clinic", null, null, null);
        long firstProduct = insertProduct("Gauze", 5, 0, null);
        long secondProduct = insertProduct("Gloves", 5, 0, null);
        LocalDate date = LocalDate.of(2040, 2, 12);

        long firstOrder = insertOrder(customer, date, "MediClinic Snapshot", OrderStatus.DRAFT, null);
        long secondOrder = insertOrder(customer, date, "MediClinic Snapshot", OrderStatus.DRAFT, null);
        long thirdOrder = insertOrder(customer, date.plusDays(1), "MediClinic Snapshot", OrderStatus.DRAFT, null);
        insertOrder(otherCustomer, date, "MediClinic Snapshot", OrderStatus.DRAFT, null);
        insertOrder(customer, date, "MediClinic Snapshot", OrderStatus.CANCELLED, null);
        insertOrder(customer, date.minusDays(1), "MediClinic Snapshot", OrderStatus.DRAFT, null);
        insertOrder(customer, date, "MediClinic Snapshot", OrderStatus.DRAFT, FIXTURE_TIME);

        insertItem(firstOrder, firstProduct, "Gauze", 2, "2.25");
        insertItem(firstOrder, secondProduct, "Gloves", 1, "5.50");
        insertItem(secondOrder, firstProduct, "Gauze", 1, "10.00");

        Sort totalDescending = Sort.by(Sort.Order.desc("totalAmount"));
        var first = orders.searchSummaries("mediclinic", OrderStatus.DRAFT, customer, date, date.plusDays(1),
                PageRequest.of(0, 2, totalDescending));
        var second = orders.searchSummaries("mediclinic", OrderStatus.DRAFT, customer, date, date.plusDays(1),
                PageRequest.of(1, 2, totalDescending));

        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.getContent()).extracting(OrderSummary::getId).containsExactly(firstOrder, secondOrder);
        assertThat(first.getContent().getFirst().getItemCount()).isEqualTo(2);
        assertThat(first.getContent().getFirst().getTotalAmount()).isEqualByComparingTo("10.00");
        assertThat(second.getContent()).extracting(OrderSummary::getId).containsExactly(thirdOrder);
        assertThat(second.getContent().getFirst().getItemCount()).isZero();
        assertThat(second.getContent().getFirst().getTotalAmount()).isEqualByComparingTo("0.00");

        String orderNumber = orders.findById(firstOrder).orElseThrow().getOrderNumber();
        assertThat(orders.findByOrderNumberAndDeletedAtIsNull(orderNumber)).isPresent();
        assertThat(orders.searchSummaries(orderNumber, null, customer, null, null, Pageable.unpaged()).getContent())
                .extracting(OrderSummary::getId).containsExactly(firstOrder);
        assertThat(orders.findByCustomerId(customer, Pageable.unpaged()).getTotalElements()).isEqualTo(5);
        assertThat(customers.isReferencedByOrders(customer)).isTrue();
    }

    @Test
    void projectsSnapshotDetailsAndCalculatesWideDecimalAmounts() {
        long customer = insertCustomer("Current customer", null, null, null);
        long product = insertProduct("Current product", 20, 0, null);
        long order = insertOrder(customer, LocalDate.of(2041, 1, 1), "Historical customer", OrderStatus.DRAFT, null);
        long item = insertItem(order, product, "Historical product", Integer.MAX_VALUE, "9999999999.99");

        BigDecimal expected = new BigDecimal("9999999999.99").multiply(BigDecimal.valueOf(Integer.MAX_VALUE));
        assertThat(orders.findHeaderById(order)).hasValueSatisfying(header -> {
            assertThat(header.getCustomerName()).isEqualTo("Historical customer");
            assertThat(header.getCurrencyCode()).isEqualTo("EUR");
            assertThat(header.getTotalAmount()).isEqualByComparingTo(expected);
        });
        assertThat(items.findDetailsByOrderId(order)).singleElement().satisfies(detail -> {
            assertThat(detail.getProductName()).isEqualTo("Historical product");
            assertThat(detail.getLineTotal()).isEqualByComparingTo(expected);
        });
        assertThat(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(item, order)).isPresent();
        assertThat(items.findAllByOrder_IdAndOrder_DeletedAtIsNullOrderByIdAsc(order)).hasSize(1);
        assertThat(items.calculateOrderTotal(order)).isEqualByComparingTo(expected);
    }

    @Test
    void excludesDeletedOrdersFromNormalReadsButRetainsCustomerReferences() {
        long customer = insertCustomer("Deleted order customer", null, null, null);
        long product = insertProduct("Deleted order product", 5, 0, null);
        long order = insertOrder(customer, LocalDate.of(2042, 1, 1), "Deleted order snapshot", OrderStatus.DRAFT,
                FIXTURE_TIME);
        long item = insertItem(order, product, "Deleted item snapshot", 1, "2.50");
        String orderNumber = jdbc.queryForObject("select order_number from dbo.orders where id = ?", String.class, order);

        assertThat(orders.findById(order)).isEmpty();
        assertThat(orders.findByOrderNumberAndDeletedAtIsNull(orderNumber)).isEmpty();
        assertThat(orders.findLockedByIdAndDeletedAtIsNull(order)).isEmpty();
        assertThat(orders.findHeaderById(order)).isEmpty();
        assertThat(orders.findByCustomerId(customer, Pageable.unpaged()).getContent()).isEmpty();
        assertThat(items.findByIdAndOrder_IdAndOrder_DeletedAtIsNull(item, order)).isEmpty();
        assertThat(items.findDetailsByOrderId(order)).extracting(OrderItemDetail::getId).isEmpty();
        assertThat(items.calculateOrderTotal(order)).isEqualByComparingTo("0.00");
        assertThat(customers.isReferencedByOrders(customer)).isTrue();
    }

    @Test
    void detectsAndRejectsDuplicateProductsInOneOrder() {
        long customer = insertCustomer("Duplicate product customer", null, null, null);
        long product = insertProduct("Duplicate product", 5, 0, null);
        long order = insertOrder(customer, LocalDate.of(2043, 1, 1), "Duplicate product snapshot", OrderStatus.DRAFT, null);

        insertItem(order, product, "First line", 1, "2.50");

        assertThat(items.existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(order, product)).isTrue();
        assertThatThrownBy(() -> insertItem(order, product, "Duplicate line", 2, "2.50"))
                .isInstanceOf(DuplicateKeyException.class).hasMessageContaining("UQ_order_items_order_product");
    }

    @Test
    void deductsAvailableStockAndUpdatesTheVersionAndAuditTimestamp() {
        long productId = insertProduct("Atomic stock product", 5, 0, null);
        long archivedProductId = insertProduct("Archived stock product", 5, 0, FIXTURE_TIME);
        Product product = products.findLockedById(productId).orElseThrow();

        assertThat(products.deductAvailableStock(productId, 3)).isEqualTo(1);
        assertThat(products.deductAvailableStock(productId, 3)).isZero();
        assertThat(products.deductAvailableStock(productId, 0)).isZero();
        assertThat(products.deductAvailableStock(archivedProductId, 1)).isZero();
        entityManager.refresh(product);

        assertThat(product.getStockQuantity()).isEqualTo(2);
        assertThat(product.getVersion()).isEqualTo(1);
        assertThat(product.getUpdatedAt()).isAfter(FIXTURE_TIME);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentDeductionsCannotOversellTheSameProduct() throws Exception {
        long product = insertProduct("Contested stock " + UUID.randomUUID(), 5, 0, null);
        var transactions = new TransactionTemplate(transactionManager);
        var start = new CountDownLatch(1);

        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> {
                start.await();
                return transactions.execute(status -> products.deductAvailableStock(product, 4));
            });
            var second = executor.submit(() -> {
                start.await();
                return transactions.execute(status -> products.deductAvailableStock(product, 4));
            });
            start.countDown();

            assertThat(new Integer[] {first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)})
                    .containsExactlyInAnyOrder(0, 1);
            assertThat(products.findById(product)).hasValueSatisfying(result -> {
                assertThat(result.getStockQuantity()).isEqualTo(1);
                assertThat(result.getVersion()).isEqualTo(1);
            });
        } finally {
            jdbc.update("delete from dbo.products where id = ?", product);
        }
    }

    private long insertCustomer(String name, String email, String phone, LocalDateTime archivedAt) {
        return jdbc.queryForObject("""
                insert into dbo.customers (name, email, phone, archived_at)
                output inserted.id values (?, ?, ?, ?)
                """, Long.class, name, email, phone, archivedAt);
    }

    private long insertProduct(String name, long stock, long threshold, LocalDateTime archivedAt) {
        return jdbc.queryForObject("""
                insert into dbo.products (name, unit_price, stock_quantity, low_stock_threshold, archived_at, updated_at)
                output inserted.id values (?, ?, ?, ?, ?, ?)
                """, Long.class, name, new BigDecimal("1.00"), stock, threshold, archivedAt, FIXTURE_TIME);
    }

    private long insertOrder(long customer, LocalDate date, String snapshot, OrderStatus status, LocalDateTime deletedAt) {
        return jdbc.queryForObject("""
                insert into dbo.orders (customer_id, order_date, customer_name, status, deleted_at)
                output inserted.id values (?, ?, ?, ?, ?)
                """, Long.class, customer, date, snapshot, status.name(), deletedAt);
    }

    private long insertItem(long order, long product, String snapshot, int quantity, String unitPrice) {
        return jdbc.queryForObject("""
                insert into dbo.order_items (order_id, product_id, product_name, quantity, unit_price)
                output inserted.id values (?, ?, ?, ?, ?)
                """, Long.class, order, product, snapshot, quantity, new BigDecimal(unitPrice));
    }
}
