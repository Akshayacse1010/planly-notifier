package com.planly.notifier.domain.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notification_attempts",
        uniqueConstraints = @UniqueConstraint(name = "uq_notification_attempt_no", columnNames = {"notification_id", "attempt_no"}))
public class NotificationAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notification_id", nullable = false)
    private NotificationRecord notification;

    @Column(name = "attempt_no", nullable = false)
    private int attemptNo;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Column(name = "success", nullable = false)
    private boolean success;

    @Column(name = "transient_error", nullable = false)
    private boolean transientError;

    @Column(name = "error_code", length = 100)
    private String errorCode;

    @Column(name = "error_message")
    private String errorMessage;

    protected NotificationAttempt() {
    }

    public NotificationAttempt(NotificationRecord notification,
                               int attemptNo,
                               Instant startedAt,
                               Instant finishedAt,
                               boolean success,
                               boolean transientError,
                               String errorCode,
                               String errorMessage) {
        this.notification = notification;
        this.attemptNo = attemptNo;
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.success = success;
        this.transientError = transientError;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
    }

    public Long getId() { return id; }
    public NotificationRecord getNotification() { return notification; }
    public int getAttemptNo() { return attemptNo; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public boolean isSuccess() { return success; }
    public boolean isTransientError() { return transientError; }
    public String getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
}
