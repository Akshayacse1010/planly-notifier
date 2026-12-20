package com.planly.notifier.infrastructure.persistence;

import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.model.NotificationRecord;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRecordRepository extends JpaRepository<NotificationRecord, Long> {

    /**
     * Atomically ensures a unique notification row exists for (date, recipient, channel) without racing.
     */
    @Modifying
    @Query(value = """
            INSERT INTO notifications (notification_date, recipient, channel, status, task_count, total_est_minutes, attempt_count, created_at, updated_at)
            VALUES (:date, :recipient, :channel, 'PENDING', 0, 0, 0, NOW(), NOW())
            ON CONFLICT (notification_date, recipient, channel) DO NOTHING
            """, nativeQuery = true)
    void insertIgnore(@Param("date") LocalDate date,
                      @Param("recipient") String recipient,
                      @Param("channel") String channel);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT n FROM NotificationRecord n
            WHERE n.notificationDate = :date
              AND n.recipient = :recipient
              AND n.channel = :channel
            """)
    Optional<NotificationRecord> findByKeyForUpdate(@Param("date") LocalDate date,
                                                    @Param("recipient") String recipient,
                                                    @Param("channel") NotificationChannel channel);

    Optional<NotificationRecord> findByNotificationDateAndRecipientAndChannel(LocalDate date,
                                                                            String recipient,
                                                                            NotificationChannel channel);

    List<NotificationRecord> findAllByOrderByNotificationDateDescCreatedAtDesc();

    List<NotificationRecord> findByNotificationDateOrderByCreatedAtDesc(LocalDate date);
}
