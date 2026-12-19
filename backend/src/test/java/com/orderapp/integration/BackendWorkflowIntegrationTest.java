package com.orderapp.integration;

import com.orderapp.testsupport.SqlFailure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

class BackendWorkflowIntegrationTest extends BackendIntegrationSupport {

    @Autowired
    private SqlFailure sqlFailure;

    @Test
    void confirmsAndCancelsWithAuditedDeductionsAndRestoresArchivedStockOnce() throws Exception {
        var customer = createCustomer("Confirmation clinic", true);
        var first = createProduct("Gauze", "12.40", 10);
        var second = createProduct("Tape", "2.50", 20);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        long firstId = id(first);
        long secondId = id(second);
        var firstAdded = addItem(orderId, firstId, 3, version(draft));
        var fullDraft = addItem(orderId, secondId, 4, version(firstAdded));

        var confirmed = exchange(transition(orderId, "CONFIRMED", version(fullDraft)), 200);
        assertThat(confirmed.required("status").asString()).isEqualTo("CONFIRMED");
        String confirmedAt = confirmed.required("confirmedAt").asString();
        assertThat(LocalDateTime.parse(confirmedAt))
                .isAfterOrEqualTo(LocalDateTime.parse(fullDraft.required("createdAt").asString()));
        assertThat(version(confirmed)).isEqualTo(version(fullDraft) + 1);
        assertThat(confirmed.required("totalAmount").asString()).isEqualTo("47.20");
        assertThat(stock(firstId)).isEqualTo(7);
        assertThat(stock(secondId)).isEqualTo(16);
        assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isEqualTo(2);
        assertPersistedMovement(orderId, firstId, "ORDER_DEDUCTION", -3, 10, 7);
        assertPersistedMovement(orderId, secondId, "ORDER_DEDUCTION", -4, 20, 16);

        var pending = jdbc.queryForMap("""
                SELECT n.recipient_email, n.delivery_status, n.notification_type, n.pdf_attachment_required,
                       n.attempt_count, n.next_attempt_at
                FROM dbo.email_notifications n JOIN dbo.order_status_history h ON h.id = n.status_history_id
                WHERE h.order_id = ? AND h.from_status = 'DRAFT' AND h.to_status = 'CONFIRMED'
                """, orderId);
        assertThat(pending).containsEntry("recipient_email", "phase6@example.com")
                .containsEntry("delivery_status", "PENDING")
                .containsEntry("notification_type", "ORDER_CONFIRMATION")
                .containsEntry("pdf_attachment_required", true).containsEntry("attempt_count", 0);
        assertThat(pending.get("next_attempt_at")).isNotNull();

        assertProblem(mvc.perform(delete("/api/orders/{orderId}/items/{itemId}", orderId, id(confirmed.required("items").get(0)))
                        .param("expectedOrderVersion", Long.toString(version(confirmed))))
                .andReturn(), 409, "BUSINESS_RULE_VIOLATION");
        assertProblem(mvc.perform(transition(orderId, "CONFIRMED", version(confirmed))).andReturn(),
                409, "BUSINESS_RULE_VIOLATION");

        var currentProduct = exchange(get("/api/products/{id}", firstId), 200);
        assertThat(version(currentProduct)).isEqualTo(version(first) + 1);
        exchange(json(post("/api/products/{id}/archive", firstId),
                Map.of("expectedVersion", version(currentProduct))), 200);

        var cancelled = exchange(transition(orderId, "CANCELLED", version(confirmed)), 200);
        assertThat(cancelled.required("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.required("confirmedAt").asString()).isEqualTo(confirmedAt);
        assertThat(stock(firstId)).isEqualTo(10);
        assertThat(stock(secondId)).isEqualTo(20);
        assertThat(exchange(get("/api/products/{id}", firstId), 200).required("archivedAt").isNull()).isFalse();
        assertPersistedMovement(orderId, firstId, "ORDER_RESTORE", 3, 7, 10);
        assertPersistedMovement(orderId, secondId, "ORDER_RESTORE", 4, 16, 20);

        assertProblem(mvc.perform(transition(orderId, "CANCELLED", version(cancelled))).andReturn(),
                409, "BUSINESS_RULE_VIOLATION");
        var timeline = exchange(get("/api/orders/{id}/status-history", orderId), 200);
        assertThat(timeline.size()).isEqualTo(3);
        assertThat(timeline.get(1).required("toStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(timeline.get(2).required("fromStatus").asString()).isEqualTo("CONFIRMED");
        assertThat(timeline.get(2).required("reason").asString()).isEqualTo("Phase 6 transition");
        assertThat(movementCount(orderId, "ORDER_RESTORE")).isEqualTo(2);
        assertThat(outboxCount(orderId)).isEqualTo(2);
        var cancellation = jdbc.queryForMap("""
                SELECT n.notification_type, n.delivery_status, n.pdf_attachment_required
                FROM dbo.email_notifications n JOIN dbo.order_status_history h ON h.id = n.status_history_id
                WHERE h.order_id = ? AND h.to_status = 'CANCELLED'
                """, orderId);
        assertThat(cancellation).containsEntry("notification_type", "ORDER_STATUS_CHANGED")
                .containsEntry("delivery_status", "PENDING").containsEntry("pdf_attachment_required", false);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void normalTransitionsNeverChangeStockAgainAndEmailIsOptional(boolean withEmail) throws Exception {
        var customer = createCustomer("Delivery clinic", withEmail);
        var product = createProduct("Dressing", "2.00", 8);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var withItem = addItem(orderId, id(product), 2, version(draft));
        var confirmed = exchange(transition(orderId, "CONFIRMED", version(withItem)), 200);
        var processing = exchange(transition(orderId, "PROCESSING", version(confirmed)), 200);
        var shipped = exchange(transition(orderId, "SHIPPED", version(processing)), 200);
        assertProblem(mvc.perform(transition(orderId, "CANCELLED", version(shipped))).andReturn(),
                409, "BUSINESS_RULE_VIOLATION");
        var delivered = exchange(transition(orderId, "DELIVERED", version(shipped)), 200);

        assertThat(delivered.required("status").asString()).isEqualTo("DELIVERED");
        assertThat(delivered.required("confirmedAt").asString()).isEqualTo(confirmed.required("confirmedAt").asString());
        assertThat(stock(id(product))).isEqualTo(6);
        assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isOne();
        assertThat(movementCount(orderId, "ORDER_RESTORE")).isZero();
        assertThat(historyCount(orderId)).isEqualTo(5);
        assertThat(outboxCount(orderId)).isEqualTo(withEmail ? 4 : 0);
    }

    @Test
    void cancelsDraftWithoutChangingStockOrQueuingMail() throws Exception {
        var customer = createCustomer("Draft cancellation clinic", true);
        var product = createProduct("Draft supply", "2.00", 8);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var withItem = addItem(orderId, id(product), 2, version(draft));

        var cancelled = exchange(transition(orderId, "CANCELLED", version(withItem)), 200);

        assertThat(cancelled.required("status").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.required("confirmedAt").isNull()).isTrue();
        assertThat(stock(id(product))).isEqualTo(8);
        assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isZero();
        assertThat(movementCount(orderId, "ORDER_RESTORE")).isZero();
        assertThat(historyCount(orderId)).isEqualTo(2);
        assertThat(outboxCount(orderId)).isZero();
    }

    @ParameterizedTest(name = "rolls back when write {1} to {0} fails")
    @CsvSource({"products,2,products", "stock_movements,2,stock_movements",
            "order_status_history,1,stock_movements", "email_notifications,1,order_status_history"})
    void rollsBackAfterRealSqlServerWriteFailure(String table, int occurrence, String precedingWrite) throws Exception {
        var customer = createCustomer("Rollback clinic", true);
        var first = createProduct("Rollback gauze", "2.00", 8);
        var second = createProduct("Rollback tape", "3.00", 10);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        long firstId = id(first);
        long secondId = id(second);
        var one = addItem(orderId, firstId, 2, version(draft));
        var two = addItem(orderId, secondId, 3, version(one));

        assertThat(jdbc.queryForObject("SELECT OBJECT_ID(?)", Integer.class, SqlFailure.MISSING_TABLE)).isNull();
        try (var failure = sqlFailure.failOn(table, occurrence)) {
            var response = mvc.perform(transition(orderId, "CONFIRMED", version(two))).andReturn();
            assertThat(failure.triggered()).as("The expected write was replaced").isTrue();
            assertThat(failure.priorWrites()).contains(precedingWrite);
            assertProblem(response, 500, "INTERNAL_ERROR");
        }

        var verification = new TransactionTemplate(transactionManager);
        verification.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        verification.setReadOnly(true);
        verification.executeWithoutResult(status -> {
            assertThat(stock(firstId)).isEqualTo(8);
            assertThat(stock(secondId)).isEqualTo(10);
            assertThat(jdbc.queryForObject("SELECT version FROM dbo.products WHERE id = ?", Long.class, firstId))
                    .isEqualTo(version(first));
            assertThat(jdbc.queryForObject("SELECT version FROM dbo.products WHERE id = ?", Long.class, secondId))
                    .isEqualTo(version(second));
            assertThat(jdbc.queryForMap("SELECT status, version, confirmed_at FROM dbo.orders WHERE id = ?", orderId))
                    .containsEntry("status", "DRAFT").containsEntry("version", version(two))
                    .containsEntry("confirmed_at", null);
            assertThat(count("SELECT COUNT(*) FROM dbo.stock_movements WHERE order_id = ?", orderId)).isZero();
            assertThat(historyCount(orderId)).isOne();
            assertThat(outboxCount(orderId)).isZero();
        });
    }

    private void assertPersistedMovement(long orderId, long productId, String type, long delta, long before, long after) {
        var movement = jdbc.queryForMap("""
                SELECT quantity_delta, balance_before, balance_after, occurred_at FROM dbo.stock_movements
                WHERE order_id = ? AND product_id = ? AND movement_type = ?
                """, orderId, productId, type);
        assertThat(movement).containsEntry("quantity_delta", delta).containsEntry("balance_before", before)
                .containsEntry("balance_after", after);
        assertThat(movement.get("occurred_at")).isNotNull();
    }

}
