package com.orderapp.model.entity;

import com.orderapp.model.enums.EmailDeliveryStatus;
import com.orderapp.model.enums.EmailNotificationType;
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
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.Nationalized;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "email_notifications", schema = "dbo", uniqueConstraints =
        @UniqueConstraint(name = "UQ_email_notifications_status_history_type", columnNames = {"status_history_id", "notification_type"}))
public class EmailNotification extends AuditedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "status_history_id", nullable = false, foreignKey = @ForeignKey(name = "FK_email_notifications_status_history"))
    private OrderStatusHistory statusHistory;

    @Enumerated(EnumType.STRING)
    @Column(name = "notification_type", length = 24, nullable = false)
    private EmailNotificationType notificationType;

    @Nationalized
    @NotBlank
    @Email
    @Size(max = 254)
    @Column(name = "recipient_email", length = 254, nullable = false)
    private String recipientEmail;

    @Nationalized
    @Column(name = "subject", length = 255, nullable = false)
    private String subject;

    @JdbcTypeCode(SqlTypes.LONG32NVARCHAR)
    @Column(name = "message_body", nullable = false, columnDefinition = "nvarchar(max)")
    private String messageBody;

    @Column(name = "pdf_attachment_required", nullable = false)
    private boolean pdfAttachmentRequired;

    @Enumerated(EnumType.STRING)
    @Column(name = "delivery_status", length = 16, nullable = false)
    private EmailDeliveryStatus deliveryStatus = EmailDeliveryStatus.PENDING;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "next_attempt_at", nullable = false, columnDefinition = "datetime2(3)")
    private LocalDateTime nextAttemptAt;

    @Column(name = "claim_token", columnDefinition = "uniqueidentifier")
    private UUID claimToken;

    @Column(name = "lease_expires_at", columnDefinition = "datetime2(3)")
    private LocalDateTime leaseExpiresAt;

    @Column(name = "sent_at", columnDefinition = "datetime2(3)")
    private LocalDateTime sentAt;

    @Nationalized
    @Column(name = "last_error", length = 1000)
    private String lastError;

    private EmailNotification(OrderStatusHistory event, String recipient, String subject, String messageBody,
                              LocalDateTime nextAttemptAt) {
        this.statusHistory = Objects.requireNonNull(event);
        this.recipientEmail = Objects.requireNonNull(recipient);
        this.subject = Objects.requireNonNull(subject);
        this.messageBody = Objects.requireNonNull(messageBody);
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt);
        this.pdfAttachmentRequired = event.getToStatus() == OrderStatus.CONFIRMED;
        this.notificationType = pdfAttachmentRequired
                ? EmailNotificationType.ORDER_CONFIRMATION : EmailNotificationType.ORDER_STATUS_CHANGED;
    }

    public static EmailNotification pending(OrderStatusHistory event, String recipient, String subject,
                                            String messageBody, LocalDateTime nextAttemptAt) {
        return new EmailNotification(event, recipient, subject, messageBody, nextAttemptAt);
    }
}
