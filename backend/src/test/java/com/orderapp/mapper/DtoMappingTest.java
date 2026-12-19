package com.orderapp.mapper;

import com.orderapp.dto.request.PageOptions;
import com.orderapp.dto.request.order.OrderItemRequests;
import com.orderapp.dto.request.order.OrderRequests;
import com.orderapp.model.entity.Customer;
import com.orderapp.model.entity.Order;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.entity.Product;
import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.OrderStatus;
import com.orderapp.model.enums.StockMovementType;
import com.orderapp.repository.OrderRepository;
import com.orderapp.repository.projection.CustomerSelection;
import com.orderapp.repository.projection.OrderHeader;
import com.orderapp.repository.projection.OrderItemDetail;
import com.orderapp.repository.projection.OrderSummary;
import com.orderapp.repository.projection.ProductSelection;
import org.hibernate.proxy.HibernateProxy;
import org.hibernate.proxy.LazyInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class DtoMappingTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 6, 15, 8, 0);

    @Test
    void mapsCustomerAndProductEntitiesWithAuditAndVersion() {
        Customer customer = mock(Customer.class);
        when(customer.getId()).thenReturn(1L);
        when(customer.getCustomerNumber()).thenReturn("CUS-000001");
        when(customer.getName()).thenReturn("Clinic");
        when(customer.getBillingAddress()).thenReturn("Billing address");
        when(customer.getArchivedAt()).thenReturn(CREATED_AT.plusDays(1));
        when(customer.getCreatedAt()).thenReturn(CREATED_AT);
        when(customer.getVersion()).thenReturn(4L);

        var customerDetail = CustomerMapper.toDetail(customer);
        assertThat(customerDetail.billingAddress()).isEqualTo("Billing address");
        assertThat(customerDetail.createdAt()).isEqualTo(CREATED_AT);
        assertThat(CustomerMapper.toListItem(customer).archivedAt()).isEqualTo(customerDetail.archivedAt());
        assertThat(customerDetail.version()).isEqualTo(4L);
        verify(customer, never()).getBusinessSequence();

        Product product = mock(Product.class);
        when(product.getId()).thenReturn(2L);
        when(product.getProductNumber()).thenReturn("PRD-000002");
        when(product.getUnitPrice()).thenReturn(new BigDecimal("12.40"));
        when(product.getStockQuantity()).thenReturn(24L);
        when(product.getLowStockThreshold()).thenReturn(5L);
        when(product.getUpdatedAt()).thenReturn(CREATED_AT);
        when(product.getVersion()).thenReturn(6L);

        var productDetail = ProductMapper.toDetail(product);
        assertThat(productDetail.unitPrice()).isEqualTo(new BigDecimal("12.40"));
        assertThat(productDetail.updatedAt()).isEqualTo(CREATED_AT);
        assertThat(ProductMapper.toListItem(product).stockQuantity()).isEqualTo(24L);
        assertThat(productDetail.version()).isEqualTo(6L);
        verify(product, never()).getBusinessSequence();
    }

    @Test
    void mapsSelectionProjectionsAndSerializesPricesExactly() {
        CustomerSelection customer = mock(CustomerSelection.class);
        when(customer.getId()).thenReturn(1L);
        when(customer.getCustomerNumber()).thenReturn("CUS-000001");
        when(customer.getName()).thenReturn("Clinic");
        assertThat(CustomerMapper.toSelection(customer).customerNumber()).isEqualTo("CUS-000001");

        ProductSelection product = mock(ProductSelection.class);
        when(product.getId()).thenReturn(2L);
        when(product.getProductNumber()).thenReturn("PRD-000002");
        when(product.getUnitPrice()).thenReturn(new BigDecimal("12.40"));
        when(product.getStockQuantity()).thenReturn(3L);

        var selection = ProductMapper.toSelection(product);
        assertThat(selection.stockQuantity()).isEqualTo(3L);

        var json = JsonMapper.builder().build();
        assertThat(json.writeValueAsString(selection)).contains("\"unitPrice\":\"12.40\"")
                .doesNotContain("businessSequence");
        var catalogPriceRequest = json.readValue("""
                {"productId":2,"quantity":1,"expectedOrderVersion":0}
                """, OrderItemRequests.Save.class);
        assertThat(catalogPriceRequest.unitPrice()).isNull();
        assertThat(catalogPriceRequest.expectedOrderVersion()).isZero();
        var override = json.readValue("""
                {"productId":2,"quantity":1,"unitPrice":"12.40","expectedOrderVersion":0}
                """, OrderItemRequests.Save.class);
        assertThat(override.unitPrice()).isEqualTo(new BigDecimal("12.40"));
    }

    @Test
    void preservesHistoricalSnapshotsAndProjectionTotalsWithoutRecalculation() {
        OrderHeader header = mock(OrderHeader.class);
        when(header.getId()).thenReturn(9L);
        when(header.getOrderNumber()).thenReturn("ORD-000009");
        when(header.getOrderDate()).thenReturn(CREATED_AT.toLocalDate());
        when(header.getCustomerName()).thenReturn("Historical clinic");
        when(header.getCustomerEmail()).thenReturn("old@example.com");
        when(header.getCustomerBillingAddress()).thenReturn("Historical address");
        when(header.getCurrencyCode()).thenReturn("EUR");
        when(header.getConfirmedAt()).thenReturn(CREATED_AT.plusMinutes(5));
        when(header.getTotalAmount()).thenReturn(new BigDecimal("9876543210123456789.01"));
        when(header.getVersion()).thenReturn(7L);

        OrderItemDetail item = mock(OrderItemDetail.class);
        when(item.getProductName()).thenReturn("Historical product");
        when(item.getQuantity()).thenReturn(2);
        when(item.getUnitPrice()).thenReturn(new BigDecimal("5.00"));
        when(item.getLineTotal()).thenReturn(new BigDecimal("11.10"));
        var sourceItems = new ArrayList<>(List.of(item));

        var result = OrderMapper.toDetail(header, sourceItems, CREATED_AT, CREATED_AT.plusMinutes(5));
        sourceItems.clear();

        assertThat(result.customerName()).isEqualTo("Historical clinic");
        assertThat(result.customerEmail()).isEqualTo("old@example.com");
        assertThat(result.customerBillingAddress()).isEqualTo("Historical address");
        assertThat(result.confirmedAt()).isEqualTo(CREATED_AT.plusMinutes(5));
        assertThat(result.createdAt()).isEqualTo(CREATED_AT);
        assertThat(result.version()).isEqualTo(7L);
        assertThat(result.totalAmount()).isEqualTo(new BigDecimal("9876543210123456789.01"));
        assertThat(result.items()).singleElement().satisfies(detail -> {
            assertThat(detail.productName()).isEqualTo("Historical product");
            assertThat(detail.lineTotal()).isEqualTo(new BigDecimal("11.10"));
        });
        assertThatThrownBy(() -> result.items().clear()).isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void mapsPageMetadataAndMatchesOrderRepositorySortFields() {
        OrderSummary source = mock(OrderSummary.class);
        when(source.getId()).thenReturn(10L);
        when(source.getStatus()).thenReturn(OrderStatus.DRAFT);
        when(source.getTotalAmount()).thenReturn(new BigDecimal("0.00"));
        when(source.getVersion()).thenReturn(4L);

        var result = PageMapper.toResponse(new PageImpl<>(List.of(source), PageRequest.of(1, 20), 21),
                OrderMapper::toSummary);
        assertThat(result.pageNumber()).isEqualTo(1);
        assertThat(result.pageSize()).isEqualTo(20);
        assertThat(result.totalElements()).isEqualTo(21);
        assertThat(result.totalPages()).isEqualTo(2);
        assertThat(result.content()).singleElement().satisfies(summary -> {
            assertThat(summary.id()).isEqualTo(10L);
            assertThat(summary.itemCount()).isZero();
            assertThat(summary.totalAmount()).isEqualTo(new BigDecimal("0.00"));
        });
        assertThat(OrderRequests.SortField.values()).extracting(OrderRequests.SortField::property)
                .containsExactlyInAnyOrderElementsOf(OrderRepository.SUMMARY_SORT_FIELDS);

        var pageable = PageMapper.toPageable(new PageOptions(2, 10), OrderRequests.SortField.TOTAL_AMOUNT.property(),
                PageOptions.Direction.DESC);
        assertThat(pageable.getOffset()).isEqualTo(20);
        assertThat(pageable.getSort().getOrderFor("totalAmount").isDescending()).isTrue();
        assertThat(pageable.getSort().getOrderFor("id").isDescending()).isTrue();
    }

    @Test
    void mapsHistoryIdentifiersWithoutInitializingAssociations() {
        Order order = mock(Order.class, withSettings().extraInterfaces(HibernateProxy.class));
        LazyInitializer orderInitializer = mock(LazyInitializer.class);
        when(((HibernateProxy) order).getHibernateLazyInitializer()).thenReturn(orderInitializer);
        when(orderInitializer.getInternalIdentifier()).thenReturn(11L);

        Product product = mock(Product.class, withSettings().extraInterfaces(HibernateProxy.class));
        LazyInitializer productInitializer = mock(LazyInitializer.class);
        when(((HibernateProxy) product).getHibernateLazyInitializer()).thenReturn(productInitializer);
        when(productInitializer.getInternalIdentifier()).thenReturn(12L);

        StockMovement movement = mock(StockMovement.class);
        when(movement.getProduct()).thenReturn(product);
        when(movement.getMovementType()).thenReturn(StockMovementType.ADJUSTMENT);
        when(movement.getQuantityDelta()).thenReturn(-1L);
        when(movement.getBalanceBefore()).thenReturn(10L);
        when(movement.getBalanceAfter()).thenReturn(9L);

        OrderStatusHistory history = mock(OrderStatusHistory.class);
        when(history.getOrder()).thenReturn(order);
        when(history.getToStatus()).thenReturn(OrderStatus.DRAFT);

        var stockDto = HistoryMapper.toStockMovement(movement);
        assertThat(stockDto.productId()).isEqualTo(12L);
        assertThat(stockDto.orderId()).isNull();
        assertThat(stockDto.quantityDelta()).isEqualTo(-1L);
        assertThat(stockDto.balanceBefore()).isEqualTo(10L);
        assertThat(stockDto.balanceAfter()).isEqualTo(9L);
        assertThat(HistoryMapper.toStatusHistoryEntry(history).orderId()).isEqualTo(11L);
        assertThat(HistoryMapper.toStatusHistoryEntry(history).fromStatus()).isNull();
        verify(order, never()).getId();
        verify(product, never()).getId();
    }
}
