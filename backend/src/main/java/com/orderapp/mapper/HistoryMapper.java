package com.orderapp.mapper;

import com.orderapp.dto.response.inventory.StockMovementResponse;
import com.orderapp.dto.response.order.OrderResponses;
import com.orderapp.model.entity.BaseEntity;
import com.orderapp.model.entity.OrderStatusHistory;
import com.orderapp.model.entity.StockMovement;
import org.hibernate.proxy.HibernateProxy;

public final class HistoryMapper {

    private HistoryMapper() {
    }

    public static OrderResponses.StatusHistoryEntry toStatusHistoryEntry(OrderStatusHistory history) {
        return new OrderResponses.StatusHistoryEntry(history.getId(), identifier(history.getOrder()),
                history.getFromStatus(), history.getToStatus(), history.getReason(), history.getChangedAt());
    }

    public static StockMovementResponse toStockMovement(StockMovement movement) {
        return new StockMovementResponse(movement.getId(), identifier(movement.getProduct()),
                identifier(movement.getOrder()), movement.getMovementType(), movement.getQuantityDelta(),
                movement.getBalanceBefore(), movement.getBalanceAfter(), movement.getReason(), movement.getOccurredAt());
    }

    private static Long identifier(BaseEntity entity) {
        if (entity instanceof HibernateProxy proxy) {
            return (Long) proxy.getHibernateLazyInitializer().getInternalIdentifier();
        }
        return entity == null ? null : entity.getId();
    }
}
