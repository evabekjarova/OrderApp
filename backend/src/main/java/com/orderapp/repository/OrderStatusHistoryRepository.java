package com.orderapp.repository;

import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.enums.OrderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface OrderStatusHistoryRepository extends JpaRepository<OrderStatusHistory, Long> {

    List<OrderStatusHistory> findAllByOrder_IdOrderByChangedAtAscIdAsc(long orderId);

    Optional<OrderStatusHistory> findFirstByOrder_IdOrderByChangedAtDescIdDesc(long orderId);

    List<OrderStatusHistory> findAllByOrder_IdAndToStatusOrderByChangedAtAscIdAsc(long orderId, OrderStatus toStatus);
}
