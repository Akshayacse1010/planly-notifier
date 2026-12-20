package com.planly.notifier.application.service;

import com.planly.notifier.application.dto.NotificationHistoryResponse;
import com.planly.notifier.domain.model.NotificationAttempt;
import com.planly.notifier.domain.model.NotificationRecord;
import com.planly.notifier.infrastructure.persistence.NotificationAttemptRepository;
import com.planly.notifier.infrastructure.persistence.NotificationRecordRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationQueryService {

    private final NotificationRecordRepository notificationRepository;
    private final NotificationAttemptRepository attemptRepository;

    public NotificationQueryService(NotificationRecordRepository notificationRepository,
                                    NotificationAttemptRepository attemptRepository) {
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
    }

    @Transactional(readOnly = true)
    public List<NotificationHistoryResponse> getHistory(LocalDate dateFilter) {
        List<NotificationRecord> records = dateFilter != null
                ? notificationRepository.findByNotificationDateOrderByCreatedAtDesc(dateFilter)
                : notificationRepository.findAllByOrderByNotificationDateDescCreatedAtDesc();

        return records.stream().map(rec -> {
            List<NotificationAttempt> attempts = attemptRepository.findByNotificationIdOrderByAttemptNoAsc(rec.getId());
            return new NotificationHistoryResponse(
                    rec.getId(),
                    rec.getNotificationDate(),
                    rec.getRecipient(),
                    rec.getChannel(),
                    rec.getStatus(),
                    rec.getSubject(),
                    rec.getSprintNo(),
                    rec.getPlanDayNo(),
                    rec.getTaskCount(),
                    rec.getTotalEstMinutes(),
                    rec.getAttemptCount(),
                    rec.getSentAt(),
                    rec.getProviderMessageId(),
                    rec.getLastError(),
                    rec.getCreatedAt(),
                    rec.getUpdatedAt(),
                    attempts.stream().map(a -> new NotificationHistoryResponse.AttemptResponse(
                            a.getAttemptNo(),
                            a.getStartedAt(),
                            a.getFinishedAt(),
                            a.isSuccess(),
                            a.isTransientError(),
                            a.getErrorCode(),
                            a.getErrorMessage()
                    )).toList()
            );
        }).toList();
    }
}
