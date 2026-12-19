package com.orderapp.controller;

import com.orderapp.config.ApiCorsConfiguration;
import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.SelectionRequest;
import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.customer.CustomerRequests;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.dto.response.PageResponse;
import com.orderapp.dto.response.customer.CustomerResponses;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.exception.BusinessRuleViolationException;
import com.orderapp.exception.GlobalExceptionHandler;
import com.orderapp.exception.InsufficientStockException;
import com.orderapp.exception.InvalidInventoryOperationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitConfig(ApiMvcTest.MvcTestConfiguration.class)
@WebAppConfiguration
class ApiMvcTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 19);
    private static final LocalDateTime TIME = DATE.atTime(10, 30);
    private static final String ORIGIN = "http://localhost:5173";
    private static final String ITEM_REQUEST = """
            {"productId":12,"quantity":2,"unitPrice":"12.40","expectedOrderVersion":1}
            """;
    private static final String STATUS_REQUEST = """
            {"targetStatus":"CONFIRMED","expectedVersion":2}
            """;

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private CustomerService customers;

    @MockitoBean
    private ProductService products;

    @MockitoBean
    private OrderService orders;

    @MockitoBean
    private OrderItemService items;

    @MockitoBean
    private OrderStatusService statuses;

    @MockitoBean
    private StockMovementService movements;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void servesMasterListAndBindsFlatFiltersAndPagination() throws Exception {
        var order = new OrderResponses.Summary(40L, "ORD-000040", DATE, "Clinic", OrderStatus.DRAFT, 2,
                new BigDecimal("24.80"), 1);
        var request = new OrderRequests.Search("Clinic", OrderStatus.DRAFT, 5L, DATE, DATE.plusDays(1),
                OrderRequests.SortField.TOTAL_AMOUNT, PageOptions.Direction.DESC, new PageOptions(1, 5));
        when(orders.search(request)).thenReturn(new PageResponse<>(List.of(order), 1, 5, 7, 2));

        mvc.perform(get("/api/orders").param("search", "Clinic").param("status", "DRAFT").param("customerId", "5")
                        .param("fromDate", "2026-12-19").param("toDate", "2026-12-20")
                        .param("sortBy", "TOTAL_AMOUNT").param("direction", "DESC").param("pageNumber", "1")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].itemCount").value(2))
                .andExpect(jsonPath("$.content[0].totalAmount").value("24.80"))
                .andExpect(jsonPath("$.content[0].version").value(1))
                .andExpect(jsonPath("$.pageNumber").value(1))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void servesOrderDetailsWithItemsAndDecimalStrings() throws Exception {
        when(orders.getById(40L)).thenReturn(detail(40L, 2));

        mvc.perform(get("/api/orders/40"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Clinic"))
                .andExpect(jsonPath("$.items[0].unitPrice").value("12.40"))
                .andExpect(jsonPath("$.items[0].lineTotal").value("24.80"))
                .andExpect(jsonPath("$.totalAmount").value("24.80"))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.businessSequence").doesNotExist());
    }

    @Test
    void createsAndCopiesOrdersWithLocationAndUpdatesTheExistingOrder() throws Exception {
        when(orders.create(new OrderRequests.Create(5L, DATE, null))).thenReturn(detail(40L, 0));
        when(orders.copy(40L, new OrderRequests.Copy(DATE))).thenReturn(detail(41L, 0));
        when(orders.update(eq(40L), any())).thenReturn(detail(40L, 2));

        mvc.perform(post("/api/orders").header(HttpHeaders.ORIGIN, ORIGIN).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":5,"orderDate":"2026-12-19"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/orders/40"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.id").value(40));

        mvc.perform(post("/api/orders/40/copy").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderDate":"2026-12-19"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/orders/41"));

        mvc.perform(put("/api/orders/40").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"customerId":5,"orderDate":"2026-12-19","expectedVersion":1}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));
    }

    @Test
    void appliesItemMutationsAndAdaptsTheParentVersion() throws Exception {
        when(items.add(eq(40L), any())).thenReturn(detail(40L, 2));
        when(items.update(eq(40L), eq(70L), any())).thenReturn(detail(40L, 3));
        when(items.remove(40L, 70L, new VersionRequest(3L))).thenReturn(detail(40L, 4));

        mvc.perform(post("/api/orders/40/items").contentType(MediaType.APPLICATION_JSON).content(ITEM_REQUEST))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(2));
        verify(items).add(40L, new OrderItemRequests.Save(12L, 2, new BigDecimal("12.40"), 1L));

        mvc.perform(put("/api/orders/40/items/70").contentType(MediaType.APPLICATION_JSON).content(ITEM_REQUEST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value("24.80"))
                .andExpect(jsonPath("$.version").value(3));

        mvc.perform(delete("/api/orders/40/items/70").param("expectedOrderVersion", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(4));
    }

    @Test
    void validatesRequiredDeletionVersionsAndReturnsNoContentForOrderDeletion() throws Exception {
        mvc.perform(delete("/api/orders/40"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("expectedVersion"));
        mvc.perform(delete("/api/orders/40/items/70").param("expectedOrderVersion", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("expectedOrderVersion"));
        verifyNoInteractions(items, orders);

        mvc.perform(delete("/api/orders/40").param("expectedVersion", "0"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        verify(orders).delete(40L, new VersionRequest(0L));
    }

    @Test
    void rejectsInvalidBodiesPathIdsPaginationSortAndDateRangesBeforeDelegation() throws Exception {
        mvc.perform(post("/api/orders/40/items").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":12,"quantity":0,"unitPrice":"1.001","expectedOrderVersion":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("quantity"))
                .andExpect(jsonPath("$.fieldErrors[1].field").value("unitPrice"));
        mvc.perform(get("/api/orders/0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("orderId"));
        mvc.perform(get("/api/orders").param("pageSize", "101"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("page.pageSize"));
        mvc.perform(get("/api/orders").param("sortBy", "customer.password"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("sortBy"));
        mvc.perform(get("/api/orders").param("fromDate", "2026-12-20").param("toDate", "2026-12-19"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("dateRangeValid"));
        verifyNoInteractions(items, orders);
    }

    @Test
    void handlesMalformedJsonAndInvalidEnumsWithoutEchoingInput() throws Exception {
        mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/orders/40/status-transitions").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetStatus":"unrecognized-sensitive-input","expectedVersion":2}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("targetStatus"))
                .andExpect(jsonPath("$.detail").value("The request body contains malformed JSON or invalid field values."));
        verifyNoInteractions(orders, statuses);
    }

    @Test
    void distinguishesMissingResourcesStaleVersionsAndBusinessConflicts() throws Exception {
        when(orders.getById(40L)).thenThrow(new ResourceNotFoundException("Order", 40L));
        mvc.perform(get("/api/orders/40"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:orderapp:problem:resource-not-found"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.instance").value("/api/orders/40"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        when(statuses.changeStatus(eq(40L), any())).thenThrow(
                new VersionConflictException("Order", 40L, 2L, 3L),
                new InsufficientStockException(12L, "Gauze", 2L, 1L),
                new BusinessRuleViolationException("Order status cannot change from SHIPPED to CONFIRMED."),
                new InvalidInventoryOperationException("Stock cannot be reduced below zero."));
        for (String code : List.of("VERSION_CONFLICT", "INSUFFICIENT_STOCK", "BUSINESS_RULE_VIOLATION",
                "INVALID_INVENTORY_OPERATION")) {
            mvc.perform(post("/api/orders/40/status-transitions").contentType(MediaType.APPLICATION_JSON)
                            .content(STATUS_REQUEST))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value(code));
        }
    }

    @Test
    void separatesTransientLocksKnownSqlConflictsAndUnexpectedDatabaseFailures() throws Exception {
        when(orders.getById(40L)).thenThrow(
                new OptimisticLockingFailureException("Internal entity state"),
                new CannotAcquireLockException("Internal lock details"),
                new DataIntegrityViolationException("Internal SQL", new SQLException("Sensitive SQL", "23000", 2627)),
                new DataIntegrityViolationException("Internal SQL", new SQLException("Sensitive SQL", "22000", 2628)));

        mvc.perform(get("/api/orders/40")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        mvc.perform(get("/api/orders/40")).andExpect(status().isServiceUnavailable())
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, "1"))
                .andExpect(jsonPath("$.code").value("TRANSIENT_LOCK_CONFLICT"));
        mvc.perform(get("/api/orders/40")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DATA_INTEGRITY_CONFLICT"));
        mvc.perform(get("/api/orders/40")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred. Try again later."))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    void requiresOneMovementScopeAndDelegatesFiltersToTheExistingServices() throws Exception {
        when(movements.getProductHistory(eq(12L), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));
        when(movements.getOrderHistory(eq(40L), any())).thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

        mvc.perform(get("/api/stock-movements")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("scopeValid"));
        mvc.perform(get("/api/stock-movements").param("productId", "12").param("orderId", "40"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/stock-movements").param("productId", "12").param("movementType", "RESTOCK")
                        .param("fromTime", "2026-12-19T10:30:00"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/stock-movements").param("orderId", "40")).andExpect(status().isOk());

        verify(movements).getProductHistory(12L, new StockMovementSearch(StockMovementType.RESTOCK, TIME, null,
                null, null, null));
        verify(movements).getOrderHistory(40L, new StockMovementSearch(null, null, null, null, null, null));
    }

    @Test
    void mapsCatalogSelectionAndLowStockWithoutTreatingStaticPathsAsIds() throws Exception {
        when(customers.selectActive(new SelectionRequest("Cli")))
                .thenReturn(List.of(new CustomerResponses.Selection(5L, "CUS-000005", "Clinic")));
        when(products.getLowStock(any(ProductRequests.LowStockSearch.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 5, 0, 0));

        mvc.perform(get("/api/customers/selection").param("prefix", "Cli"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].customerNumber").value("CUS-000005"));
        mvc.perform(get("/api/products/low-stock").param("pageSize", "5"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pageSize").value(5));
        verify(products).getLowStock(new ProductRequests.LowStockSearch(null, null, new PageOptions(null, 5)));
    }

    @Test
    void allowsVitePreflightAndRejectsUnconfiguredOrigins() throws Exception {
        mvc.perform(options("/api/orders/40/items").header(HttpHeaders.ORIGIN, ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
        mvc.perform(options("/api/orders/40/items").header(HttpHeaders.ORIGIN, "https://unconfigured.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        verifyNoInteractions(items);
    }

    private static OrderResponses.Detail detail(long orderId, long version) {
        var item = new OrderResponses.Item(70L, 12L, "Gauze", 2, new BigDecimal("12.40"), new BigDecimal("24.80"));
        return new OrderResponses.Detail(orderId, "ORD-000040", DATE, 5L, "Clinic", "orders@example.com", null,
                OrderStatus.DRAFT, null, "EUR", null, TIME, TIME, List.of(item), new BigDecimal("24.80"), version);
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @Import({CustomerController.class, ProductController.class, OrderController.class, OrderItemController.class,
            StockMovementController.class, QueryValidation.class, GlobalExceptionHandler.class, ApiCorsConfiguration.class})
    static class MvcTestConfiguration {

        @Bean
        @Primary
        LocalValidatorFactoryBean requestValidator() {
            return new LocalValidatorFactoryBean();
        }
    }
}
