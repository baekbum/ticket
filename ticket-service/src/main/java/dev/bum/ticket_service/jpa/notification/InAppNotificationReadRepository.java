package dev.bum.ticket_service.jpa.notification;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InAppNotificationReadRepository extends JpaRepository<InAppNotificationRead, Long> {

    boolean existsByNotificationAndUserId(InAppNotification notification, String userId);
}
