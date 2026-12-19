package com.orderapp.repository;

import com.orderapp.model.entity.OrderItem;
import com.orderapp.repository.projection.OrderItemDetail;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findAllByOrder_IdAndOrder_DeletedAtIsNullOrderByIdAsc(long orderId);

    Optional<OrderItem> findByIdAndOrder_IdAndOrder_DeletedAtIsNull(long itemId, long orderId);

    boolean existsByOrder_IdAndProduct_IdAndOrder_DeletedAtIsNull(long orderId, long productId);

    @Query("""
            select i from OrderItem i join fetch i.product
            where i.order.id = :orderId and i.order.deletedAt is null
            order by i.id
            """)
    List<OrderItem> findCopySourceItems(@Param("orderId") long orderId);

    @Query("""
            select i.id as id, i.product.id as productId, i.productName as productName,
                   i.quantity as quantity, i.unitPrice as unitPrice, i.unitPrice * i.quantity as lineTotal
            from OrderItem i
            where i.order.id = :orderId and i.order.deletedAt is null
            order by i.id
            """)
    List<OrderItemDetail> findDetailsByOrderId(@Param("orderId") long orderId);

    @Query("""
            select coalesce(sum(i.unitPrice * i.quantity), 0.00BD)
            from OrderItem i
            where i.order.id = :orderId and i.order.deletedAt is null
            """)
    BigDecimal calculateOrderTotal(@Param("orderId") long orderId);
}
