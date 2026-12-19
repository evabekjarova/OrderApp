package com.orderapp.service.impl;

import com.orderapp.dto.request.VersionRequest;
import com.orderapp.dto.request.product.ProductRequests;
import com.orderapp.exception.InvalidInventoryOperationException;
import com.orderapp.exception.ResourceNotFoundException;
import com.orderapp.exception.VersionConflictException;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.repository.ProductRepository;
import com.orderapp.repository.StockMovementRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ProductServiceTest {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final BigDecimal PRICE = new BigDecimal("12.40");

    private final ProductRepository products = mock(ProductRepository.class);
    private final StockMovementRepository stockMovements = mock(StockMovementRepository.class);
    private final ProductServiceImpl service = new ProductServiceImpl(products, stockMovements, FACTORY.getValidator());

    @AfterAll
    static void closeFactory() {
        FACTORY.close();
    }

    @Test
    void persistsInitialStockWithAMovementAndMapsGeneratedValues() {
        when(products.saveAndFlush(any(Product.class))).thenAnswer(invocation -> {
            Product product = invocation.getArgument(0);
            ReflectionTestUtils.setField(product, "id", 12L);
            ReflectionTestUtils.setField(product, "productNumber", "PRD-000012");
            return product;
        });

        var result = service.create(new ProductRequests.Create(" Gauze ", PRICE, 5L, null));

        assertThat(result.productNumber()).isEqualTo("PRD-000012");
        assertThat(result.name()).isEqualTo("Gauze");
        assertThat(result.unitPrice()).isEqualTo(PRICE);
        assertThat(result.stockQuantity()).isEqualTo(5L);
        assertThat(result.lowStockThreshold()).isZero();

        var productCaptor = ArgumentCaptor.forClass(Product.class);
        var movementCaptor = ArgumentCaptor.forClass(StockMovement.class);
        var writes = inOrder(products, stockMovements);
        writes.verify(products).saveAndFlush(productCaptor.capture());
        writes.verify(stockMovements).save(movementCaptor.capture());
        assertMovement(movementCaptor.getValue(), productCaptor.getValue(), StockMovementType.INITIAL_STOCK, 0L, 5L, null);
    }

    @Test
    void usesZeroDefaultsWithoutWritingAnArtificialMovement() {
        when(products.saveAndFlush(any(Product.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.create(new ProductRequests.Create("Tape", PRICE, null, null));

        assertThat(result.stockQuantity()).isZero();
        assertThat(result.lowStockThreshold()).isZero();
        verifyNoInteractions(stockMovements);
    }

    @Test
    void updatesCatalogFieldsWithoutChangingStockOrWritingMovements() {
        Product product = product(8L);
        when(products.findById(12L)).thenReturn(Optional.of(product));

        var result = service.update(12L, new ProductRequests.Update(" New name ", new BigDecimal("10.05"), 4L, 0L));

        assertThat(result.name()).isEqualTo("New name");
        assertThat(result.unitPrice()).isEqualTo(new BigDecimal("10.05"));
        assertThat(result.lowStockThreshold()).isEqualTo(4L);
        assertThat(result.stockQuantity()).isEqualTo(8L);
        verify(products).flush();
        verifyNoInteractions(stockMovements);
    }

    @Test
    void archivesAndReactivatesWhileRetainingStock() {
        Product product = product(8L);
        when(products.findById(12L)).thenReturn(Optional.of(product));

        var archived = service.archive(12L, new VersionRequest(0L));
        var reactivated = service.reactivate(12L, new VersionRequest(0L));

        assertThat(archived.archivedAt()).isNotNull();
        assertThat(reactivated.archivedAt()).isNull();
        assertThat(reactivated.stockQuantity()).isEqualTo(8L);
        verifyNoInteractions(stockMovements);
    }

    @Test
    void restocksAfterLockingAndReturnsTheVersionFromFlush() {
        Product product = product(8L);
        when(products.findLockedById(12L)).thenReturn(Optional.of(product));
        doAnswer(invocation -> {
            assertThat(product.getStockQuantity()).isEqualTo(11L);
            ReflectionTestUtils.setField(product, "version", 1L);
            return null;
        }).when(products).flush();

        var result = service.restock(12L, new ProductRequests.Restock(3L, 0L));

        assertThat(result.stockQuantity()).isEqualTo(11L);
        assertThat(result.version()).isEqualTo(1L);
        var movementCaptor = ArgumentCaptor.forClass(StockMovement.class);
        var writes = inOrder(products, stockMovements);
        writes.verify(products).findLockedById(12L);
        writes.verify(products).flush();
        writes.verify(stockMovements).save(movementCaptor.capture());
        assertMovement(movementCaptor.getValue(), product, StockMovementType.RESTOCK, 8L, 11L, null);
    }

    @Test
    void recordsSignedAdjustmentsIncludingADecreaseToZero() {
        Product product = product(8L);
        when(products.findLockedById(12L)).thenReturn(Optional.of(product));

        assertThat(service.adjustStock(12L, new ProductRequests.AdjustStock(-8L, " Count correction ", 0L))
                .stockQuantity()).isZero();
        assertThat(service.adjustStock(12L, new ProductRequests.AdjustStock(2L, "Found stock", 0L))
                .stockQuantity()).isEqualTo(2L);

        var captor = ArgumentCaptor.forClass(StockMovement.class);
        verify(stockMovements, times(2)).save(captor.capture());
        assertMovement(captor.getAllValues().get(0), product, StockMovementType.ADJUSTMENT, 8L, 0L, "Count correction");
        assertMovement(captor.getAllValues().get(1), product, StockMovementType.ADJUSTMENT, 0L, 2L, "Found stock");
    }

    @Test
    void rejectsInvalidQuantitiesAndBlankReasonsBeforeLocking() {
        assertThatThrownBy(() -> service.restock(12L, new ProductRequests.Restock(0L, 0L)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.adjustStock(12L, new ProductRequests.AdjustStock(0L, "Count", 0L)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.adjustStock(12L, new ProductRequests.AdjustStock(1L, " ", 0L)))
                .isInstanceOf(ConstraintViolationException.class);
        verifyNoInteractions(products, stockMovements);
    }

    @Test
    void rejectsNegativeBalanceOverflowAndArchivedStockWithoutWriting() {
        Product regular = product(8L);
        Product full = product(Long.MAX_VALUE);
        Product archived = product(4L);
        archived.archive(LocalDateTime.of(2026, 6, 15, 12, 0));
        when(products.findLockedById(12L)).thenReturn(Optional.of(regular));
        when(products.findLockedById(13L)).thenReturn(Optional.of(full));
        when(products.findLockedById(14L)).thenReturn(Optional.of(archived));

        assertThatThrownBy(() -> service.adjustStock(12L, new ProductRequests.AdjustStock(-9L, "Count", 0L)))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("below zero");
        assertThatThrownBy(() -> service.restock(13L, new ProductRequests.Restock(1L, 0L)))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("supported quantity");
        assertThatThrownBy(() -> service.adjustStock(14L, new ProductRequests.AdjustStock(1L, "Count", 0L)))
                .isInstanceOf(InvalidInventoryOperationException.class).hasMessageContaining("archived");

        assertThat(regular.getStockQuantity()).isEqualTo(8L);
        assertThat(full.getStockQuantity()).isEqualTo(Long.MAX_VALUE);
        assertThat(archived.getStockQuantity()).isEqualTo(4L);
        verify(products, never()).flush();
        verifyNoInteractions(stockMovements);
    }

    @Test
    void rejectsStaleVersionAfterLockAndReportsMissingProducts() {
        Product product = product(8L);
        ReflectionTestUtils.setField(product, "version", 2L);
        when(products.findLockedById(12L)).thenReturn(Optional.of(product));

        assertThatThrownBy(() -> service.restock(12L, new ProductRequests.Restock(1L, 1L)))
                .isInstanceOf(VersionConflictException.class).hasMessageContaining("version 2");
        assertThatThrownBy(() -> service.getById(99L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.restock(99L, new ProductRequests.Restock(1L, 0L)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThat(product.getStockQuantity()).isEqualTo(8L);
        verify(products, never()).flush();
        verifyNoInteractions(stockMovements);
    }

    @Test
    void propagatesAMovementWriteFailureToTheTransactionBoundary() {
        when(products.findLockedById(12L)).thenReturn(Optional.of(product(8L)));
        var failure = new DataIntegrityViolationException("Movement insert rejected");
        when(stockMovements.save(any(StockMovement.class))).thenThrow(failure);

        assertThatThrownBy(() -> service.restock(12L, new ProductRequests.Restock(1L, 0L))).isSameAs(failure);
        verify(products).flush();
    }

    private static Product product(long balance) {
        return new Product("Gauze", PRICE, balance, 2L);
    }

    private static void assertMovement(StockMovement movement, Product product, StockMovementType type,
                                       long before, long after, String reason) {
        assertThat(movement.getProduct()).isSameAs(product);
        assertThat(movement.getOrder()).isNull();
        assertThat(movement.getMovementType()).isEqualTo(type);
        assertThat(movement.getQuantityDelta()).isEqualTo(after - before);
        assertThat(movement.getBalanceBefore()).isEqualTo(before);
        assertThat(movement.getBalanceAfter()).isEqualTo(after);
        assertThat(movement.getReason()).isEqualTo(reason);
    }
}
