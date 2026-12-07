package dev.bum.ticket_service.jpa.notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

public interface InAppNotificationQueryRepository {

    Page<VisibleNotification> findVisible(String userId, Pageable pageable);

    List<Long> findUnreadIds(String userId, Pageable pageable);
}
