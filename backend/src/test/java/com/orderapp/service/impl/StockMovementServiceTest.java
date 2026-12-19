package com.orderapp.service.impl;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.inventory.StockMovementSearch;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.repository.StockMovementRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class StockMovementServiceTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();

    private final StockMovementRepository stockMovements = mock(StockMovementRepository.class);
    private final StockMovementServiceImpl service = new StockMovementServiceImpl(stockMovements, FACTORY.getValidator());

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void passesProductFiltersAndStablePaginationToTheRepository() {
        var from = LocalDateTime.of(2026, 6, 15, 8, 0);
        var to = from.plusHours(2);
        var page = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "occurredAt", "id"));
        var movement = StockMovement.initialStock(new Product("Gauze", BigDecimal.ONE, 8L, 0L));
        when(stockMovements.findProductHistory(12L, StockMovementType.INITIAL_STOCK, from, to, page))
                .thenReturn(new PageImpl<>(List.of(movement), page, 3));

        var result = service.getProductHistory(12L, new StockMovementSearch(StockMovementType.INITIAL_STOCK, from, to,
                null, null, new PageOptions(1, 2)));

        assertThat(result.pageNumber()).isEqualTo(1);
        assertThat(result.totalElements()).isEqualTo(3L);
        assertThat(result.content()).singleElement().satisfies(entry -> {
            assertThat(entry.movementType()).isEqualTo(StockMovementType.INITIAL_STOCK);
            assertThat(entry.balanceAfter()).isEqualTo(8L);
        });
    }

    @Test
    void delegatesOrderHistoryAndRejectsAnInvalidTimeRange() {
        var from = LocalDateTime.of(2026, 6, 15, 8, 0);
        assertThatThrownBy(() -> service.getOrderHistory(22L, new StockMovementSearch(null, from, from, null, null, null)))
                .isInstanceOf(ConstraintViolationException.class);
        verifyNoInteractions(stockMovements);

        when(stockMovements.findOrderHistory(eq(22L), eq(StockMovementType.ORDER_DEDUCTION), isNull(), isNull(), any()))
                .thenAnswer(invocation -> Page.empty(invocation.getArgument(4)));
        var result = service.getOrderHistory(22L, new StockMovementSearch(StockMovementType.ORDER_DEDUCTION, null, null,
                null, null, null));

        assertThat(result.content()).isEmpty();
        assertThat(result.pageSize()).isEqualTo(20);
    }
}
