package com.orderapp.integration;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

class BackendConcurrencyIntegrationTest extends BackendIntegrationSupport {

    @Test
    void ordersWithItemsInOppositeOrderCannotOversellSharedStock() throws Exception {
        var firstCustomer = createCustomer("First shared stock clinic", true);
        var secondCustomer = createCustomer("Second shared stock clinic", true);
        var limitedProduct = createProduct("Limited gauze", "2.00", 5);
        var otherProduct = createProduct("Shared tape", "3.00", 10);
        var first = createOrder(id(firstCustomer));
        var second = createOrder(id(secondCustomer));
        long firstId = id(first);
        long secondId = id(second);
        var firstItem = addItem(firstId, id(limitedProduct), 4, version(first));
        var firstWithItems = addItem(firstId, id(otherProduct), 2, version(firstItem));
        var secondItem = addItem(secondId, id(otherProduct), 2, version(second));
        var secondWithItems = addItem(secondId, id(limitedProduct), 4, version(secondItem));

        var requests = race(transition(firstId, "CONFIRMED", version(firstWithItems)),
                transition(secondId, "CONFIRMED", version(secondWithItems)));

        assertOneSuccessAndOneConflict(requests, "INSUFFICIENT_STOCK");
        assertThat(stock(id(limitedProduct))).isOne();
        assertThat(stock(id(otherProduct))).isEqualTo(8);
        assertThat(List.of(order(firstId).required("status").asString(), order(secondId).required("status").asString()))
                .containsExactlyInAnyOrder("CONFIRMED", "DRAFT");
        assertThat(movementCount(firstId, "ORDER_DEDUCTION") + movementCount(secondId, "ORDER_DEDUCTION"))
                .isEqualTo(2);
        assertThat(historyCount(firstId) + historyCount(secondId)).isEqualTo(3);
        assertThat(outboxCount(firstId) + outboxCount(secondId)).isOne();
    }

    @Test
    void concurrentConfirmationOfTheSameOrderDeductsAndQueuesOnlyOnce() throws Exception {
        var customer = createCustomer("Same order clinic", true);
        var product = createProduct("Same order tape", "2.00", 10);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var fullDraft = addItem(orderId, id(product), 3, version(draft));

        var requests = race(transition(orderId, "CONFIRMED", version(fullDraft)),
                transition(orderId, "CONFIRMED", version(fullDraft)));

        assertOneSuccessAndOneConflict(requests, "VERSION_CONFLICT");
        var persisted = order(orderId);
        assertThat(persisted.required("status").asString()).isEqualTo("CONFIRMED");
        assertThat(version(persisted)).isEqualTo(version(fullDraft) + 1);
        assertThat(stock(id(product))).isEqualTo(7);
        assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isOne();
        assertThat(historyCount(orderId)).isEqualTo(2);
        assertThat(outboxCount(orderId)).isOne();
    }

    @Test
    void itemModificationAndConfirmationCannotBothUseTheSameParentVersion() throws Exception {
        var customer = createCustomer("Concurrent item clinic", false);
        var product = createProduct("Concurrent item supply", "2.00", 8);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var initial = addItem(orderId, id(product), 2, version(draft));
        long itemId = id(initial.required("items").get(0));
        long expected = version(initial);

        var requests = race(transition(orderId, "CONFIRMED", expected),
                updateQuantity(orderId, itemId, id(product), expected));

        var persisted = order(orderId);
        assertThat(version(persisted)).isEqualTo(expected + 1);
        if (requests.get(0).getResponse().getStatus() == 200) {
            assertStatus(requests.get(0), 200);
            assertProblem(requests.get(1), 409, "BUSINESS_RULE_VIOLATION");
            assertThat(persisted.required("status").asString()).isEqualTo("CONFIRMED");
            assertThat(persisted.required("items").get(0).required("quantity").asInt()).isEqualTo(2);
            assertThat(stock(id(product))).isEqualTo(6);
            assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isOne();
        } else {
            assertProblem(requests.get(0), 409, "VERSION_CONFLICT");
            assertStatus(requests.get(1), 200);
            assertThat(persisted.required("status").asString()).isEqualTo("DRAFT");
            assertThat(persisted.required("items").get(0).required("quantity").asInt()).isEqualTo(3);
            assertThat(stock(id(product))).isEqualTo(8);
            assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isZero();
        }
    }

    @Test
    void concurrentCancellationRestoresStockOnlyOnce() throws Exception {
        var customer = createCustomer("Concurrent cancellation clinic", true);
        var product = createProduct("Concurrent cancellation supply", "2.00", 8);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var fullDraft = addItem(orderId, id(product), 3, version(draft));
        var confirmed = exchange(transition(orderId, "CONFIRMED", version(fullDraft)), 200);

        var requests = race(transition(orderId, "CANCELLED", version(confirmed)),
                transition(orderId, "CANCELLED", version(confirmed)));

        assertOneSuccessAndOneConflict(requests, "VERSION_CONFLICT");
        var persisted = order(orderId);
        assertThat(persisted.required("status").asString()).isEqualTo("CANCELLED");
        assertThat(version(persisted)).isEqualTo(version(confirmed) + 1);
        assertThat(stock(id(product))).isEqualTo(8);
        assertThat(movementCount(orderId, "ORDER_DEDUCTION")).isOne();
        assertThat(movementCount(orderId, "ORDER_RESTORE")).isOne();
        assertThat(historyCount(orderId)).isEqualTo(3);
        assertThat(outboxCount(orderId)).isEqualTo(2);
    }

    @Test
    void detailReadConcurrentWithItemUpdateNeverMixesVersionsAndTotals() throws Exception {
        var customer = createCustomer("Detail lock clinic", false);
        var product = createProduct("Detail lock supply", "2.00", 8);
        var draft = createOrder(id(customer));
        long orderId = id(draft);
        var initial = addItem(orderId, id(product), 2, version(draft));
        long expected = version(initial);

        var requests = race(get("/api/orders/{id}", orderId),
                updateQuantity(orderId, id(initial.required("items").get(0)), id(product), expected));
        assertStatus(requests.get(0), 200);
        assertStatus(requests.get(1), 200);
        var detail = read(requests.get(0));
        int quantity = detail.required("items").get(0).required("quantity").asInt();
        if (version(detail) == expected) {
            assertThat(quantity).isEqualTo(2);
            assertThat(detail.required("totalAmount").asString()).isEqualTo("4.00");
        } else {
            assertThat(version(detail)).isEqualTo(expected + 1);
            assertThat(quantity).isEqualTo(3);
            assertThat(detail.required("totalAmount").asString()).isEqualTo("6.00");
        }
        assertThat(order(orderId).required("totalAmount").asString()).isEqualTo("6.00");
    }

    private MockHttpServletRequestBuilder updateQuantity(long orderId, long itemId, long productId, long version) {
        return json(put("/api/orders/{id}/items/{itemId}", orderId, itemId),
                Map.of("productId", productId, "quantity", 3, "expectedOrderVersion", version));
    }

    private void assertOneSuccessAndOneConflict(List<MvcResult> results, String code) throws Exception {
        assertThat(results).extracting(result -> result.getResponse().getStatus()).containsExactlyInAnyOrder(200, 409);
        var conflict = results.get(0).getResponse().getStatus() == 409 ? results.get(0) : results.get(1);
        assertProblem(conflict, 409, code);
    }

    private List<MvcResult> race(MockHttpServletRequestBuilder first, MockHttpServletRequestBuilder second)
            throws Exception {
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2, Thread.ofPlatform().daemon().name("phase6-http-", 0).factory());
        try {
            var one = executor.submit(request(first, ready, start));
            var two = executor.submit(request(second, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).as("Both HTTP workers are ready").isTrue();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(35);
            start.countDown();
            return List.of(one.get(35, TimeUnit.SECONDS),
                    two.get(Math.max(1, deadline - System.nanoTime()), TimeUnit.NANOSECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            assertThat(executor.awaitTermination(22, TimeUnit.SECONDS)).as("HTTP workers stopped").isTrue();
        }
    }

    private Callable<MvcResult> request(MockHttpServletRequestBuilder request, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Timed out at the Phase 6 concurrency start barrier.");
            }
            return mvc.perform(request).andReturn();
        };
    }
}
