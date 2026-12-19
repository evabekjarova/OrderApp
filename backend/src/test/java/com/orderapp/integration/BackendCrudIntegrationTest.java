package com.orderapp.integration;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class BackendCrudIntegrationTest extends BackendIntegrationSupport {

    @Test
    void masterDetailLifecyclePreservesSnapshotsAndUsesDatabaseVersionsAndTotals() throws Exception {
        var customer = createCustomer("Original clinic", true);
        var gauze = createProduct("Original gauze", "12.40", 30);
        var tape = createProduct("Tape", "2.50", 20);
        var draft = createOrder(id(customer));
        long orderId = id(draft);

        assertThat(customer.required("customerNumber").asString()).matches("CUS-[0-9]{6,}");
        assertThat(gauze.required("productNumber").asString()).matches("PRD-[0-9]{6,}");
        assertThat(draft.required("orderNumber").asString()).matches("ORD-[0-9]{6,}");
        var createdAt = LocalDateTime.parse(draft.required("createdAt").asString());
        assertThat(LocalDateTime.parse(draft.required("updatedAt").asString())).isAfterOrEqualTo(createdAt);
        assertThat(draft.required("items").size()).isZero();
        assertThat(draft.required("totalAmount").isString()).isTrue();
        assertThat(draft.required("totalAmount").asString()).isEqualTo("0.00");
        var initial = exchange(get("/api/orders/{id}/status-history", orderId), 200);
        assertThat(initial.size()).isEqualTo(1);
        assertThat(id(initial.get(0))).isPositive();
        assertThat(initial.get(0).required("fromStatus").isNull()).isTrue();
        assertThat(initial.get(0).required("toStatus").asString()).isEqualTo("DRAFT");
        assertThat(LocalDateTime.parse(initial.get(0).required("changedAt").asString())).isAfterOrEqualTo(createdAt);

        var first = addItem(orderId, id(gauze), 2, version(draft));
        long firstItemId = id(first.required("items").get(0));
        var second = addItem(orderId, id(tape), 3, version(first));
        long secondItemId = id(second.required("items").get(1));
        assertThat(version(first)).isEqualTo(version(draft) + 1);
        assertThat(version(second)).isEqualTo(version(first) + 1);
        assertThat(second.required("totalAmount").asString()).isEqualTo("32.30");
        var firstItem = second.required("items").get(0);
        assertThat(firstItem.required("unitPrice").isString()).isTrue();
        assertThat(firstItem.required("lineTotal").isString()).isTrue();
        assertThat(firstItem.required("lineTotal").asString()).isEqualTo("24.80");
        assertThat(second.required("items").get(1).required("lineTotal").asString()).isEqualTo("7.50");

        exchange(json(put("/api/customers/{id}", id(customer)), Map.of("name", fixturePrefix + "Renamed clinic",
                "email", "new@example.com", "expectedVersion", version(customer))), 200);
        exchange(json(put("/api/products/{id}", id(gauze)), Map.of("name", fixturePrefix + "Renamed gauze",
                "unitPrice", "99.99", "lowStockThreshold", 0, "expectedVersion", version(gauze))), 200);

        var updated = exchange(json(put("/api/orders/{id}/items/{itemId}", orderId, firstItemId),
                Map.of("productId", id(gauze), "quantity", 2, "unitPrice", "11.05",
                        "expectedOrderVersion", version(second))), 200);
        assertThat(version(updated)).isEqualTo(version(second) + 1);
        assertThat(updated.required("totalAmount").asString()).isEqualTo("29.60");
        assertThat(updated.required("customerName").asString()).isEqualTo(fixturePrefix + "Original clinic");
        assertThat(updated.required("customerEmail").asString()).isEqualTo("phase6@example.com");
        assertThat(updated.required("items").get(0).required("productName").asString())
                .isEqualTo(fixturePrefix + "Original gauze");

        var removed = exchange(delete("/api/orders/{id}/items/{itemId}", orderId, secondItemId)
                .param("expectedOrderVersion", Long.toString(version(updated))), 200);
        var detail = order(orderId);
        assertThat(version(removed)).isEqualTo(version(updated) + 1);
        assertThat(version(detail)).isEqualTo(version(removed));
        assertThat(detail.required("items").size()).isEqualTo(1);
        assertThat(detail.required("totalAmount").asString()).isEqualTo("22.10");
        assertThat(detail.required("updatedAt").asString()).isEqualTo(draft.required("updatedAt").asString());
        assertThat(jdbc.queryForObject("SELECT updated_at FROM dbo.order_items WHERE id = ?", LocalDateTime.class,
                firstItemId)).isAfterOrEqualTo(createdAt);
        assertThat(stock(id(gauze))).isEqualTo(30);
        assertThat(stock(id(tape))).isEqualTo(20);

        var empty = createOrder(id(customer));
        var firstPage = exchange(get("/api/orders").param("customerId", Long.toString(id(customer)))
                .param("status", "DRAFT").param("search", "Clinic").param("fromDate", DATE)
                .param("toDate", DATE).param("sortBy", "TOTAL_AMOUNT").param("direction", "DESC")
                .param("pageSize", "1"), 200);
        assertThat(firstPage.required("totalElements").asLong()).isEqualTo(2);
        var summary = firstPage.required("content").get(0);
        assertThat(id(summary)).isEqualTo(orderId);
        assertThat(summary.required("itemCount").asInt()).isEqualTo(1);
        assertThat(summary.required("totalAmount").asString()).isEqualTo("22.10");
        assertThat(version(summary)).isEqualTo(version(detail));
        var nextPage = exchange(get("/api/orders").param("customerId", Long.toString(id(customer)))
                .param("sortBy", "TOTAL_AMOUNT").param("direction", "DESC").param("pageNumber", "1")
                .param("pageSize", "1"), 200);
        assertThat(id(nextPage.required("content").get(0))).isEqualTo(id(empty));
        assertThat(nextPage.required("content").get(0).required("totalAmount").asString()).isEqualTo("0.00");

        var copy = exchange(json(post("/api/orders/{id}/copy", orderId), Map.of("orderDate", "2026-12-20")), 201);
        assertThat(id(copy)).isNotEqualTo(orderId);
        assertThat(copy.required("orderNumber").asString()).isNotEqualTo(detail.required("orderNumber").asString());
        assertThat(copy.required("customerName").asString()).isEqualTo(fixturePrefix + "Renamed clinic");
        var copiedItem = copy.required("items").get(0);
        assertThat(id(copiedItem)).isNotEqualTo(firstItemId);
        assertThat(copiedItem.required("productName").asString()).isEqualTo(fixturePrefix + "Renamed gauze");
        assertThat(copiedItem.required("unitPrice").asString()).isEqualTo("11.05");
        assertThat(historyCount(id(copy))).isEqualTo(1);

        var deletion = mvc.perform(delete("/api/orders/{id}", id(copy))
                .param("expectedVersion", Long.toString(version(copy)))).andReturn();
        assertStatus(deletion, 204);
        assertThat(deletion.getResponse().getContentAsByteArray()).isEmpty();
        assertProblem(mvc.perform(get("/api/orders/{id}", id(copy))).andReturn(), 404, "RESOURCE_NOT_FOUND");
        assertThat(count("SELECT COUNT(*) FROM dbo.orders WHERE id = ? AND deleted_at IS NOT NULL", id(copy))).isOne();
        assertThat(count("SELECT COUNT(*) FROM dbo.order_items WHERE order_id = ?", id(copy))).isOne();
        assertThat(historyCount(id(copy))).isOne();
    }

    @Test
    void returnsRealValidationMissingAndConcurrencyProblemsOverHttp() throws Exception {
        assertProblem(mvc.perform(json(post("/api/orders"), Map.of("customerId", 0, "orderDate", DATE))).andReturn(),
                400, "VALIDATION_ERROR");
        assertProblem(mvc.perform(get("/api/orders/{id}", Long.MAX_VALUE)).andReturn(), 404, "RESOURCE_NOT_FOUND");

        var customer = createCustomer("Conflict clinic", false);
        var product = createProduct("Conflict product", "1.00", 1);
        var draft = createOrder(id(customer));
        var item = addItem(id(draft), id(product), 2, version(draft));

        assertProblem(mvc.perform(transition(id(draft), "CONFIRMED", version(draft))).andReturn(),
                409, "VERSION_CONFLICT");
        assertProblem(mvc.perform(transition(id(draft), "CONFIRMED", version(item))).andReturn(),
                409, "INSUFFICIENT_STOCK");
        assertProblem(mvc.perform(transition(id(draft), "SHIPPED", version(item))).andReturn(),
                409, "BUSINESS_RULE_VIOLATION");
        assertThat(order(id(draft)).required("status").asString()).isEqualTo("DRAFT");
        assertThat(stock(id(product))).isEqualTo(1);
        assertThat(movementCount(id(draft), "ORDER_DEDUCTION")).isZero();
        assertThat(historyCount(id(draft))).isOne();
        assertThat(outboxCount(id(draft))).isZero();
    }
}
