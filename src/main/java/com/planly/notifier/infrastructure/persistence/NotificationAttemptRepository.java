package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.model.NotificationAttempt;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAttemptRepository extends JpaRepository<NotificationAttempt, Long> {
    List<NotificationAttempt> findByNotificationIdOrderByAttemptNoAsc(Long notificationId);
}
