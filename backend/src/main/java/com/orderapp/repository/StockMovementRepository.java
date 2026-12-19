package com.orderapp.repository;

import com.orderapp.model.entity.StockMovement;
import com.orderapp.model.enums.StockMovementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    String MOVEMENT_FILTERS = """
              and (:movementType is null or m.movementType = :movementType)
              and (:fromTime is null or m.occurredAt >= :fromTime)
              and (:toTime is null or m.occurredAt < :toTime)
            """;

    Sort DEFAULT_HISTORY_SORT = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("id"));

    // Time ranges are half-open: fromTime inclusive, toTime exclusive.
    default Page<StockMovement> findProductHistory(long productId, StockMovementType movementType,
                                                   LocalDateTime fromTime, LocalDateTime toTime, Pageable pageable) {
        return queryProductHistory(productId, movementType, fromTime, toTime,
                RepositoryQuerySupport.stable(pageable, DEFAULT_HISTORY_SORT));
    }

    @Query("select m from StockMovement m where m.product.id = :productId\n" + MOVEMENT_FILTERS)
    Page<StockMovement> queryProductHistory(@Param("productId") long productId,
                                            @Param("movementType") StockMovementType movementType,
                                            @Param("fromTime") LocalDateTime fromTime,
                                            @Param("toTime") LocalDateTime toTime, Pageable pageable);

    default Page<StockMovement> findOrderHistory(long orderId, StockMovementType movementType,
                                                 LocalDateTime fromTime, LocalDateTime toTime, Pageable pageable) {
        return queryOrderHistory(orderId, movementType, fromTime, toTime,
                RepositoryQuerySupport.stable(pageable, DEFAULT_HISTORY_SORT));
    }

    @Query("select m from StockMovement m where m.order.id = :orderId\n" + MOVEMENT_FILTERS)
    Page<StockMovement> queryOrderHistory(@Param("orderId") long orderId,
                                          @Param("movementType") StockMovementType movementType,
                                          @Param("fromTime") LocalDateTime fromTime,
                                          @Param("toTime") LocalDateTime toTime, Pageable pageable);

    default List<StockMovement> findOrderDeductions(long orderId) {
        return findAllByOrder_IdAndMovementTypeOrderByProduct_IdAscIdAsc(orderId, StockMovementType.ORDER_DEDUCTION);
    }

    List<StockMovement> findAllByOrder_IdAndMovementTypeOrderByProduct_IdAscIdAsc(
            long orderId, StockMovementType movementType);

    boolean existsByOrder_IdAndProduct_IdAndMovementType(long orderId, long productId, StockMovementType movementType);

    boolean existsByOrder_IdAndMovementType(long orderId, StockMovementType movementType);
}
