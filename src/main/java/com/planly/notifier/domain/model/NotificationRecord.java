package com.planly.notifier.domain.model;

import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.enums.NotificationStatus;
import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "notifications",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_notification_date_recipient_channel",
                columnNames = {"notification_date", "recipient", "channel"}))
public class NotificationRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "notification_date", nullable = false)
    private LocalDate notificationDate;

    @Column(name = "recipient", nullable = false, length = 320)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 32)
    private NotificationChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private NotificationStatus status;

    @Column(name = "subject", length = 300)
    private String subject;

    @Column(name = "sprint_no")
    private Integer sprintNo;

    @Column(name = "plan_day_no")
    private Integer planDayNo;

    @Column(name = "task_count", nullable = false)
    private int taskCount;

    @Column(name = "total_est_minutes", nullable = false)
    private int totalEstMinutes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "quote_id")
    private MotivationalQuote quote;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "lock_owner", length = 160)
    private String lockOwner;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "provider_message_id", length = 255)
    private String providerMessageId;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected NotificationRecord() {
    }

    public NotificationRecord(LocalDate notificationDate,
                              String recipient,
                              NotificationChannel channel,
                              Instant now) {
        this.notificationDate = notificationDate;
        this.recipient = recipient;
        this.channel = channel;
        this.status = NotificationStatus.PENDING;
        this.attemptCount = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public boolean isAlreadySent() {
        return this.status == NotificationStatus.SENT;
    }

    public boolean isActivelyLocked(Instant now, Duration staleLockThreshold) {
        return this.status == NotificationStatus.PROCESSING
                && this.lockedAt != null
                && this.lockedAt.plus(staleLockThreshold).isAfter(now);
    }

    public void claimForProcessing(String owner, Instant now) {
        this.status = NotificationStatus.PROCESSING;
        this.lockOwner = owner;
        this.lockedAt = now;
        this.updatedAt = now;
    }

    public void attachPlanMetadata(String subject,
                                   Integer sprintNo,
                                   Integer planDayNo,
                                   int taskCount,
                                   int totalEstMinutes,
                                   MotivationalQuote quote,
                                   Instant now) {
        this.subject = subject;
        this.sprintNo = sprintNo;
        this.planDayNo = planDayNo;
        this.taskCount = taskCount;
        this.totalEstMinutes = totalEstMinutes;
        this.quote = quote;
        this.updatedAt = now;
    }

    public int nextAttemptNumber() {
        this.attemptCount += 1;
        return this.attemptCount;
    }

    public void markSent(String providerMessageId, Instant now) {
        this.status = NotificationStatus.SENT;
        this.sentAt = now;
        this.providerMessageId = providerMessageId;
        this.lastError = null;
        this.lockOwner = null;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public void markFailed(String errorSummary, Instant now) {
        this.status = NotificationStatus.FAILED;
        this.lastError = errorSummary;
        this.lockOwner = null;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public void markSkippedNoTasks(Instant now) {
        this.status = NotificationStatus.SKIPPED_NO_TASKS;
        this.taskCount = 0;
        this.totalEstMinutes = 0;
        this.lockOwner = null;
        this.lockedAt = null;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public LocalDate getNotificationDate() { return notificationDate; }
    public String getRecipient() { return recipient; }
    public NotificationChannel getChannel() { return channel; }
    public NotificationStatus getStatus() { return status; }
    public String getSubject() { return subject; }
    public Integer getSprintNo() { return sprintNo; }
    public Integer getPlanDayNo() { return planDayNo; }
    public int getTaskCount() { return taskCount; }
    public int getTotalEstMinutes() { return totalEstMinutes; }
    public MotivationalQuote getQuote() { return quote; }
    public int getAttemptCount() { return attemptCount; }
    public String getLockOwner() { return lockOwner; }
    public Instant getLockedAt() { return lockedAt; }
    public Instant getSentAt() { return sentAt; }
    public String getProviderMessageId() { return providerMessageId; }
    public String getLastError() { return lastError; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
