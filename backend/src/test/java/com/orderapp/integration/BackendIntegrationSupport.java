package com.orderapp.integration;

import com.orderapp.testsupport.SqlServerBackendTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SqlServerBackendTest
abstract class BackendIntegrationSupport {

    protected static final String DATE = "2026-12-19";
    protected static final String OUTBOX_FOR_ORDER = """
            SELECT COUNT(*) FROM dbo.email_notifications n
            JOIN dbo.order_status_history h ON h.id = n.status_history_id WHERE h.order_id = ?
            """;

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected PlatformTransactionManager transactionManager;

    private final JsonMapper json = JsonMapper.builder().build();
    protected String fixturePrefix;

    @BeforeEach
    void useUniqueFixtureScope() {
        fixturePrefix = "P6-" + UUID.randomUUID().toString() + "-";
    }

    @AfterEach
    void deleteOnlyFixturesCreatedByThisTest() {
        String pattern = fixturePrefix + "%";
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            jdbc.update("""
                    DELETE n FROM dbo.email_notifications n
                    JOIN dbo.order_status_history h ON h.id = n.status_history_id
                    JOIN dbo.orders o ON o.id = h.order_id
                    JOIN dbo.customers c ON c.id = o.customer_id WHERE c.name LIKE ?
                    """, pattern);
            jdbc.update("""
                    DELETE h FROM dbo.order_status_history h
                    JOIN dbo.orders o ON o.id = h.order_id
                    JOIN dbo.customers c ON c.id = o.customer_id WHERE c.name LIKE ?
                    """, pattern);
            jdbc.update("""
                    DELETE m FROM dbo.stock_movements m
                    JOIN dbo.products p ON p.id = m.product_id
                    LEFT JOIN dbo.orders o ON o.id = m.order_id
                    LEFT JOIN dbo.customers c ON c.id = o.customer_id
                    WHERE (m.order_id IS NULL AND p.name LIKE ?) OR c.name LIKE ?
                    """, pattern, pattern);
            jdbc.update("""
                    DELETE i FROM dbo.order_items i JOIN dbo.orders o ON o.id = i.order_id
                    JOIN dbo.customers c ON c.id = o.customer_id WHERE c.name LIKE ?
                    """, pattern);
            jdbc.update("""
                    DELETE o FROM dbo.orders o
                    JOIN dbo.customers c ON c.id = o.customer_id WHERE c.name LIKE ?
                    """, pattern);
            jdbc.update("DELETE FROM dbo.products WHERE name LIKE ?", pattern);
            jdbc.update("DELETE FROM dbo.customers WHERE name LIKE ?", pattern);
        });
    }

    protected JsonNode createCustomer(String name, boolean withEmail) throws Exception {
        var body = withEmail
                ? Map.of("name", fixturePrefix + name, "email", "phase6@example.com", "billingAddress", "Original address")
                : Map.of("name", fixturePrefix + name);
        return exchange(json(post("/api/customers"), body), 201);
    }

    protected JsonNode createProduct(String name, String price, long stock) throws Exception {
        return exchange(json(post("/api/products"), Map.of("name", fixturePrefix + name, "unitPrice", price,
                "initialStock", stock)), 201);
    }

    protected JsonNode createOrder(long customerId) throws Exception {
        return exchange(json(post("/api/orders"), Map.of("customerId", customerId, "orderDate", DATE,
                "note", "Phase 6 fixture")), 201);
    }

    protected JsonNode addItem(long orderId, long productId, int quantity, long version) throws Exception {
        return exchange(json(post("/api/orders/{id}/items", orderId), Map.of("productId", productId,
                "quantity", quantity, "expectedOrderVersion", version)), 201);
    }

    protected JsonNode order(long id) throws Exception {
        return exchange(get("/api/orders/{id}", id), 200);
    }

    protected MockHttpServletRequestBuilder transition(long orderId, String target, long version) {
        return json(post("/api/orders/{id}/status-transitions", orderId), Map.of(
                "targetStatus", target, "expectedVersion", version, "reason", "Phase 6 transition"));
    }

    protected MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, Map<String, ?> body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    protected JsonNode exchange(MockHttpServletRequestBuilder request, int expectedStatus) throws Exception {
        var result = mvc.perform(request).andReturn();
        assertStatus(result, expectedStatus);
        return read(result);
    }

    protected void assertProblem(MvcResult result, int expectedStatus, String code) throws Exception {
        assertStatus(result, expectedStatus);
        assertThat(result.getResponse().getContentType()).startsWith(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        var error = read(result);
        assertThat(error.path("code").asString()).isEqualTo(code);
        assertThat(error.path("status").asInt()).isEqualTo(expectedStatus);
        assertThat(error.path("type").asString()).startsWith("urn:orderapp:problem:");
        assertThat(error.path("instance").asString()).isEqualTo(result.getRequest().getRequestURI());
        assertThat(result.getResponse().getContentAsString()).doesNotContain("jdbc:sqlserver", "ORDERAPP_TEST_DB_PASSWORD",
                "__orderapp_phase6_failure", "stackTrace");
    }

    protected void assertStatus(MvcResult result, int expectedStatus) throws Exception {
        assertThat(result.getResponse().getStatus())
                .as("%s %s: %s", result.getRequest().getMethod(), result.getRequest().getRequestURI(),
                        result.getResponse().getContentAsString()).isEqualTo(expectedStatus);
    }

    protected JsonNode read(MvcResult result) throws Exception {
        return json.readTree(result.getResponse().getContentAsByteArray());
    }

    protected long stock(long productId) {
        return jdbc.queryForObject("SELECT stock_quantity FROM dbo.products WHERE id = ?", Long.class, productId);
    }

    protected int movementCount(long orderId, String type) {
        return count("SELECT COUNT(*) FROM dbo.stock_movements WHERE order_id = ? AND movement_type = ?", orderId, type);
    }

    protected int historyCount(long orderId) {
        return count("SELECT COUNT(*) FROM dbo.order_status_history WHERE order_id = ?", orderId);
    }

    protected int outboxCount(long orderId) {
        return count(OUTBOX_FOR_ORDER, orderId);
    }

    protected int count(String sql, Object... arguments) {
        return jdbc.queryForObject(sql, Integer.class, arguments);
    }

    protected static long id(JsonNode value) {
        return value.required("id").asLong();
    }

    protected static long version(JsonNode value) {
        return value.required("version").asLong();
    }

}
