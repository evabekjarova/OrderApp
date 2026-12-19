package com.orderapp.model.entity;

import com.orderapp.model.enums.OrderStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Generated;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Immutable
@Entity
@Table(name = "order_status_history", schema = "dbo")
public class OrderStatusHistory extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, foreignKey = @ForeignKey(name = "FK_order_status_history_order"))
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 16)
    private OrderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", length = 16, nullable = false)
    private OrderStatus toStatus;

    @Nationalized
    @Column(name = "reason", length = 500)
    private String reason;

    @Generated
    @Column(name = "changed_at", nullable = false, updatable = false, columnDefinition = "datetime2(3)")
    private LocalDateTime changedAt;

    private OrderStatusHistory(Order order) {
        this.order = order;
        toStatus = OrderStatus.DRAFT;
    }

    public static OrderStatusHistory initialDraft(Order order) {
        order.requireDraft();
        return new OrderStatusHistory(order);
    }
}
