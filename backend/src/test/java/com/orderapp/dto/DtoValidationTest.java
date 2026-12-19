package com.orderapp.dto;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.model.enums.OrderStatus;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class DtoValidationTest {

    private static final LocalDate ORDER_DATE = LocalDate.of(2026, 6, 15);
    private static ValidatorFactory factory;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
    }

    @AfterAll
    static void closeValidatorFactory() {
        factory.close();
    }

    @Test
    void limitsCustomerFieldsAndAcceptsAbsentContactDetails() {
        var invalid = new CustomerRequests.Update(" ", "not-an-email", "1".repeat(41), "A".repeat(501), -1L);
        assertThat(invalidFields(invalid)).containsExactlyInAnyOrder("name", "email", "phone", "billingAddress",
                "expectedVersion");

        assertThat(invalidFields(new CustomerRequests.Create("C".repeat(201), null, null, null))).containsOnly("name");
        assertThat(invalidFields(new CustomerRequests.Create("Clinic", null, null, null))).isEmpty();
        assertThat(invalidFields(new VersionRequest(null))).containsOnly("expectedVersion");
        assertThat(invalidFields(new VersionRequest(0L))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "1.001", "10000000000.00"})
    void rejectsPricesOutsideSqlDecimalShape(String price) {
        BigDecimal amount = new BigDecimal(price);
        assertThat(invalidFields(new ProductRequests.Create("Gauze", amount, 0L, 0L))).containsOnly("unitPrice");
        assertThat(invalidFields(new ProductRequests.Update("Gauze", amount, 0L, 0L))).containsOnly("unitPrice");
        assertThat(invalidFields(new OrderItemRequests.Save(1L, 1, amount, 0L))).containsOnly("unitPrice");
    }

    @Test
    void acceptsBoundaryAmountsAndCatalogPricing() {
        var product = new ProductRequests.Create("Gauze", new BigDecimal("9999999999.99"), null, null);
        assertThat(invalidFields(product)).isEmpty();
        assertThat(product.initialStock()).isZero();
        assertThat(product.lowStockThreshold()).isZero();
        assertThat(invalidFields(new ProductRequests.Create("Gauze", BigDecimal.ZERO, 0L, 0L))).isEmpty();
        assertThat(invalidFields(new OrderItemRequests.Save(1L, Integer.MAX_VALUE, null, 0L))).isEmpty();
    }

    @Test
    void checksRequiredFieldsAndVersionsOnOrderMutations() {
        assertThat(invalidFields(new OrderRequests.Create(0L, null, "N".repeat(2001))))
                .containsExactlyInAnyOrder("customerId", "orderDate", "note");
        assertThat(invalidFields(new OrderRequests.Update(2L, ORDER_DATE, null, null)))
                .containsOnly("expectedVersion");
        assertThat(invalidFields(new OrderRequests.Copy(null))).containsOnly("orderDate");
        assertThat(invalidFields(new OrderRequests.ChangeStatus(null, -1L, "X".repeat(501))))
                .containsExactlyInAnyOrder("targetStatus", "expectedVersion", "reason");
        assertThat(invalidFields(new OrderRequests.ChangeStatus(OrderStatus.CANCELLED, 0L, null))).isEmpty();
        assertThat(invalidFields(new OrderItemRequests.Save(-1L, 0, null, -1L)))
                .containsExactlyInAnyOrder("productId", "quantity", "expectedOrderVersion");
        assertThat(invalidFields(new OrderItemRequests.Save(null, null, null, null)))
                .containsExactlyInAnyOrder("productId", "quantity", "expectedOrderVersion");
    }

    @Test
    void checksStockQuantitiesAndAdjustmentReasons() {
        assertThat(invalidFields(new ProductRequests.Create(" ", null, -1L, -1L)))
                .containsExactlyInAnyOrder("name", "unitPrice", "initialStock", "lowStockThreshold");
        assertThat(invalidFields(new ProductRequests.Update("P".repeat(201), BigDecimal.ZERO, null, 0L)))
                .containsExactlyInAnyOrder("name", "lowStockThreshold");
        assertThat(invalidFields(new ProductRequests.Restock(0L, null)))
                .containsExactlyInAnyOrder("quantity", "expectedVersion");
        assertThat(invalidFields(new ProductRequests.AdjustStock(0L, " ", 1L)))
                .containsExactlyInAnyOrder("nonZeroAdjustment", "reason");
        assertThat(invalidFields(new ProductRequests.AdjustStock(-5L, "Corrected count", 1L))).isEmpty();
        assertThat(invalidFields(new ProductRequests.AdjustStock(5L, "Corrected count", 1L))).isEmpty();
    }

    @Test
    void validatesPaginationBoundsAndAppliesDefaults() {
        var defaults = new CustomerRequests.Search(null, null, null, null, null);
        assertThat(defaults.page()).isEqualTo(new PageOptions(0, 20));
        assertThat(defaults.sortBy()).isEqualTo(CustomerRequests.SortField.NAME);
        assertThat(defaults.direction()).isEqualTo(PageOptions.Direction.ASC);
        assertThat(invalidFields(defaults)).isEmpty();

        assertThat(invalidFields(new ProductRequests.LowStockSearch(null, null, new PageOptions(-1, 101))))
                .containsExactlyInAnyOrder("page.pageNumber", "page.pageSize");
        assertThat(invalidFields(new PageOptions(0, 0))).containsOnly("pageSize");
        assertThat(invalidFields(new PageOptions(Integer.MAX_VALUE, 100))).containsOnly("offsetWithinRange");
        assertThat(invalidFields(new PageOptions(0, 100))).isEmpty();
        assertThat(invalidFields(new SelectionRequest("S".repeat(201)))).containsOnly("prefix");
    }

    @Test
    void validatesInclusiveOrderDatesAndHalfOpenStockTimes() {
        var invalidOrderSearch = new OrderRequests.Search(null, null, 0L, ORDER_DATE, ORDER_DATE.minusDays(1),
                null, null, new PageOptions(0, 101));
        assertThat(invalidFields(invalidOrderSearch))
                .containsExactlyInAnyOrder("customerId", "dateRangeValid", "page.pageSize");
        assertThat(invalidFields(new OrderRequests.Search(null, null, null, ORDER_DATE, ORDER_DATE, null, null, null)))
                .isEmpty();

        LocalDateTime time = ORDER_DATE.atStartOfDay();
        assertThat(invalidFields(new StockMovementSearch(null, time, time, null, null, null)))
                .containsOnly("timeRangeValid");
        assertThat(invalidFields(new StockMovementSearch(null, time, time.plusHours(1), null, null, null))).isEmpty();
        assertThat(invalidFields(new StockMovementSearch(null, null, time, null, null, null))).isEmpty();
    }

    private static <T> Set<String> invalidFields(T value) {
        return factory.getValidator().validate(value).stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(Collectors.toSet());
    }
}
