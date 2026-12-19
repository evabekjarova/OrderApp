package com.orderapp.repository;

import com.orderapp.model.entity.EmailNotification;
import com.orderapp.model.enums.EmailDeliveryStatus;
import com.orderapp.model.enums.EmailNotificationType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface EmailNotificationRepository extends JpaRepository<EmailNotification, Long> {

    Slice<EmailNotification> findByDeliveryStatusOrderByNextAttemptAtAscIdAsc(
            EmailDeliveryStatus deliveryStatus, Pageable pageable);

    List<EmailNotification> findAllByStatusHistory_IdOrderByIdAsc(long statusHistoryId);

    boolean existsByStatusHistory_IdAndNotificationType(long statusHistoryId, EmailNotificationType notificationType);

    default Slice<EmailNotification> findReadyForDelivery(LocalDateTime now, Pageable pageable) {
        return findByDeliveryStatusInAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
                List.of(EmailDeliveryStatus.PENDING, EmailDeliveryStatus.RETRY), now,
                RepositoryQuerySupport.withSort(pageable, Sort.unsorted()));
    }

    Slice<EmailNotification> findByDeliveryStatusInAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAscIdAsc(
            Collection<EmailDeliveryStatus> deliveryStatuses, LocalDateTime now, Pageable pageable);

    Slice<EmailNotification> findByDeliveryStatusAndLeaseExpiresAtLessThanEqualOrderByLeaseExpiresAtAscIdAsc(
            EmailDeliveryStatus deliveryStatus, LocalDateTime now, Pageable pageable);
}
