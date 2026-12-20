package com.planly.notifier.application.service;

import com.planly.notifier.application.dto.DailyPlanResponse;
import com.planly.notifier.application.dto.EmailPreviewResponse;
import com.planly.notifier.application.dto.NotificationExecutionResult;
import com.planly.notifier.application.service.DailyEmailComposer.ComposedEmail;
import com.planly.notifier.application.service.QuoteSelectionService.QuoteView;
import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.enums.NotificationStatus;
import com.planly.notifier.domain.exception.DomainException;
import com.planly.notifier.domain.exception.NotificationDeliveryException;
import com.planly.notifier.domain.model.MotivationalQuote;
import com.planly.notifier.domain.model.NotificationAttempt;
import com.planly.notifier.domain.model.NotificationRecord;
import com.planly.notifier.domain.port.NotificationSender;
import com.planly.notifier.domain.port.NotificationSender.DeliveryReceipt;
import com.planly.notifier.domain.port.NotificationSender.NotificationMessage;
import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.config.AppProperties;
import com.planly.notifier.infrastructure.persistence.MotivationalQuoteRepository;
import com.planly.notifier.infrastructure.persistence.NotificationAttemptRepository;
import com.planly.notifier.infrastructure.persistence.NotificationRecordRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Orchestrates idempotent daily notification execution with database-backed locking,
 * transient retry with exponential backoff, and strict post-acceptance state transitions.
 *
 * Transaction boundary design:
 *  1. Claim transaction (short, holds FOR UPDATE lock briefly): inserts row via ON CONFLICT DO NOTHING,
 *     checks SENT / active PROCESSING lease, and transitions to PROCESSING before releasing the lock.
 *  2. External SMTP delivery happens OUTSIDE any DB transaction so network timeouts never hold locks.
 *  3. Each attempt and the final SENT/FAILED state commit immediately in their own short transaction.
 */
@Service
public class DailyNotificationService {

    private static final Logger log = LoggerFactory.getLogger(DailyNotificationService.class);

    private final ScheduleQueryService scheduleQueryService;
    private final QuoteSelectionService quoteSelectionService;
    private final DailyEmailComposer emailComposer;
    private final NotificationChannelRegistry channelRegistry;
    private final NotificationRecordRepository notificationRepository;
    private final NotificationAttemptRepository attemptRepository;
    private final MotivationalQuoteRepository quoteRepository;
    private final TimeProvider timeProvider;
    private final AppProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final Sleeper sleeper;

    @Autowired
    public DailyNotificationService(ScheduleQueryService scheduleQueryService,
                                    QuoteSelectionService quoteSelectionService,
                                    DailyEmailComposer emailComposer,
                                    NotificationChannelRegistry channelRegistry,
                                    NotificationRecordRepository notificationRepository,
                                    NotificationAttemptRepository attemptRepository,
                                    MotivationalQuoteRepository quoteRepository,
                                    TimeProvider timeProvider,
                                    AppProperties properties,
                                    TransactionTemplate transactionTemplate) {
        this(scheduleQueryService, quoteSelectionService, emailComposer, channelRegistry,
                notificationRepository, attemptRepository, quoteRepository, timeProvider,
                properties, transactionTemplate, Thread::sleep);
    }

    /**
     * Visible for unit/integration testing with a deterministic no-op sleeper.
     */
    DailyNotificationService(ScheduleQueryService scheduleQueryService,
                             QuoteSelectionService quoteSelectionService,
                             DailyEmailComposer emailComposer,
                             NotificationChannelRegistry channelRegistry,
                             NotificationRecordRepository notificationRepository,
                             NotificationAttemptRepository attemptRepository,
                             MotivationalQuoteRepository quoteRepository,
                             TimeProvider timeProvider,
                             AppProperties properties,
                             TransactionTemplate transactionTemplate,
                             Sleeper sleeper) {
        this.scheduleQueryService = scheduleQueryService;
        this.quoteSelectionService = quoteSelectionService;
        this.emailComposer = emailComposer;
        this.channelRegistry = channelRegistry;
        this.notificationRepository = notificationRepository;
        this.attemptRepository = attemptRepository;
        this.quoteRepository = quoteRepository;
        this.timeProvider = timeProvider;
        this.properties = properties;
        this.transactionTemplate = transactionTemplate;
        this.sleeper = sleeper;
    }

    public EmailPreviewResponse preview(LocalDate date) {
        LocalDate targetDate = date != null ? date : timeProvider.today();
        QuoteView quote = quoteSelectionService.peekNextQuote();
        Optional<DailyPlanResponse> planOpt = scheduleQueryService.findDailyPlan(targetDate);
        if (planOpt.isEmpty() || planOpt.get().tasks().isEmpty()) {
            return new EmailPreviewResponse(
                    targetDate,
                    timeProvider.zoneId().getId(),
                    false,
                    null,
                    quote.text(),
                    quote.author(),
                    0, 0, 0, 0,
                    null,
                    null
            );
        }

        DailyPlanResponse plan = planOpt.get();
        ComposedEmail email = emailComposer.compose(plan, quote);
        return new EmailPreviewResponse(
                targetDate,
                timeProvider.zoneId().getId(),
                true,
                email.subject(),
                quote.text(),
                quote.author(),
                plan.sprintNo(),
                plan.planDayNo(),
                plan.totalTasks(),
                plan.totalEstimatedMinutes(),
                email.plainTextBody(),
                email.htmlBody()
        );
    }

    public NotificationExecutionResult sendDailyReminder(LocalDate overrideDate, boolean dryRunOverride) {
        LocalDate targetDate = overrideDate != null ? overrideDate : timeProvider.today();
        String recipient = properties.notification().recipient();
        boolean dryRun = dryRunOverride || properties.notification().dryRun();
        NotificationChannel channel = properties.notification().channel();

        if (!properties.notification().enabled() && !dryRun) {
            log.info("Daily notifications disabled via configuration; skipping date={}", targetDate);
            return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.PENDING,
                    false, false, false, false, 0, null, "Notifications are disabled");
        }
        if (dryRun) {
            EmailPreviewResponse preview = preview(targetDate);
            log.info("Dry run completed date={} hasTasks={} taskCount={} subject=\"{}\"",
                    targetDate, preview.hasTasks(), preview.taskCount(), preview.subject());
            return new NotificationExecutionResult(targetDate, recipient,
                    preview.hasTasks() ? NotificationStatus.PENDING : NotificationStatus.SKIPPED_NO_TASKS,
                    false, false, false, true, 0, preview.subject(),
                    preview.hasTasks() ? "Dry run succeeded (no email sent)" : "Dry run: no tasks scheduled for date");
        }
        if (recipient == null || recipient.isBlank()) {
            throw new DomainException("REMINDER_EMAIL_TO environment variable is not configured");
        }

        return executeIdempotentSend(targetDate, recipient.trim(), channel);
    }

    public NotificationExecutionResult sendManualTest(LocalDate date, String overrideRecipient, boolean forceResend) {
        LocalDate targetDate = date != null ? date : timeProvider.today();
        String recipient = (overrideRecipient != null && !overrideRecipient.isBlank())
                ? overrideRecipient.trim()
                : properties.notification().recipient();
        if (recipient == null || recipient.isBlank()) {
            throw new DomainException("Recipient email is required (provide in request or set REMINDER_EMAIL_TO)");
        }

        if (!forceResend) {
            return executeIdempotentSend(targetDate, recipient, properties.notification().channel());
        }

        // Manual forced test send does NOT overwrite or corrupt the scheduled daily idempotency record.
        DailyPlanResponse plan = scheduleQueryService.findDailyPlan(targetDate)
                .filter(p -> !p.tasks().isEmpty())
                .orElseThrow(() -> new DomainException("No tasks scheduled for date: " + targetDate));

        QuoteView quote = quoteSelectionService.peekNextQuote();
        ComposedEmail email = emailComposer.compose(plan, quote);
        NotificationSender sender = channelRegistry.getSender(properties.notification().channel());
        String correlationId = "test-" + targetDate + "-" + UUID.randomUUID();
        DeliveryReceipt receipt = sender.send(new NotificationMessage(
                recipient,
                "[TEST] " + email.subject(),
                email.htmlBody(),
                email.plainTextBody(),
                correlationId
        ));
        log.info("Manual test email accepted recipient={} date={} messageId={}",
                recipient, targetDate, receipt.providerMessageId());
        return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.SENT,
                true, false, false, false, 1, "[TEST] " + email.subject(),
                "Test email sent successfully (messageId=" + receipt.providerMessageId() + ")");
    }

    private NotificationExecutionResult executeIdempotentSend(LocalDate targetDate,
                                                              String recipient,
                                                              NotificationChannel channel) {
        String lockOwner = "instance-" + UUID.randomUUID().toString().substring(0, 8);
        Duration staleThreshold = Duration.ofMinutes(properties.notification().staleLockMinutes());

        ClaimDecision claim = claimNotification(targetDate, recipient, channel, lockOwner, staleThreshold);
        if (claim.outcome() == ClaimOutcome.ALREADY_SENT) {
            log.info("Skipping duplicate notification date={} recipient={} channel={} alreadySentAt={}",
                    targetDate, recipient, channel, claim.record().getSentAt());
            return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.SENT,
                    false, true, false, false, claim.record().getAttemptCount(),
                    claim.record().getSubject(), "Notification already sent for this date and recipient");
        }
        if (claim.outcome() == ClaimOutcome.ACTIVE_LOCK) {
            log.warn("Notification already being processed date={} recipient={} lockOwner={} lockedAt={}",
                    targetDate, recipient, claim.record().getLockOwner(), claim.record().getLockedAt());
            return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.PROCESSING,
                    false, false, true, false, claim.record().getAttemptCount(),
                    claim.record().getSubject(), "Another worker is actively processing this notification");
        }

        Long notificationId = claim.record().getId();
        Optional<DailyPlanResponse> planOpt = scheduleQueryService.findDailyPlan(targetDate);
        if (planOpt.isEmpty() || planOpt.get().tasks().isEmpty()) {
            transactionTemplate.executeWithoutResult(status -> {
                NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
                rec.markSkippedNoTasks(timeProvider.now());
                notificationRepository.save(rec);
            });
            log.info("No tasks scheduled for date={}; marked notification SKIPPED_NO_TASKS", targetDate);
            return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.SKIPPED_NO_TASKS,
                    false, false, false, false, 0, null, "No tasks scheduled for " + targetDate);
        }

        DailyPlanResponse plan = planOpt.get();
        // Reserve quote rotation once per notification record (reuse previously selected quote on retries).
        QuoteView quote = resolveQuoteForNotification(notificationId, targetDate);
        ComposedEmail email = emailComposer.compose(plan, quote);

        transactionTemplate.executeWithoutResult(status -> {
            NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
            MotivationalQuote quoteEntity = quote.id() != null
                    ? quoteRepository.findById(quote.id()).orElse(null) : null;
            rec.attachPlanMetadata(email.subject(), plan.sprintNo(), plan.planDayNo(),
                    plan.totalTasks(), plan.totalEstimatedMinutes(), quoteEntity, timeProvider.now());
            notificationRepository.save(rec);
        });

        NotificationSender sender = channelRegistry.getSender(channel);
        int maxAttempts = properties.notification().maxAttempts();
        long delayMs = properties.notification().initialRetryDelayMs();
        double multiplier = Math.max(1.0, properties.notification().retryBackoffMultiplier());
        String correlationId = "daily-" + targetDate + "-n" + notificationId;

        int attemptsUsed = 0;
        String lastError = null;

        for (int retryIndex = 0; retryIndex < maxAttempts; retryIndex++) {
            Instant startedAt = timeProvider.now();
            int attemptNo = transactionTemplate.execute(status -> {
                NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
                int next = rec.nextAttemptNumber();
                notificationRepository.save(rec);
                return next;
            });
            attemptsUsed = attemptNo;

            try {
                DeliveryReceipt receipt = sender.send(new NotificationMessage(
                        recipient,
                        email.subject(),
                        email.htmlBody(),
                        email.plainTextBody(),
                        correlationId + "-a" + attemptNo
                ));
                Instant finishedAt = timeProvider.now();
                recordSuccess(notificationId, attemptNo, startedAt, finishedAt, receipt.providerMessageId());
                log.info("Daily notification SENT date={} recipient={} notificationId={} attemptNo={} messageId={}",
                        targetDate, recipient, notificationId, attemptNo, receipt.providerMessageId());
                return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.SENT,
                        true, false, false, false, attemptNo, email.subject(),
                        "Email accepted by provider (messageId=" + receipt.providerMessageId() + ")");

            } catch (NotificationDeliveryException ex) {
                Instant finishedAt = timeProvider.now();
                lastError = ex.getMessage();
                recordFailureAttempt(notificationId, attemptNo, startedAt, finishedAt,
                        ex.isTransientFailure(), ex.getErrorCode(), ex.getMessage());

                boolean hasRetriesLeft = retryIndex + 1 < maxAttempts;
                if (!ex.isTransientFailure() || !hasRetriesLeft) {
                    log.error("Daily notification FAILED permanently or exhausted retries date={} recipient={} attemptNo={} transient={} code={} error=\"{}\"",
                            targetDate, recipient, attemptNo, ex.isTransientFailure(), ex.getErrorCode(), ex.getMessage());
                    break;
                }

                log.warn("Transient notification failure date={} attemptNo={} retryingInMs={} code={} error=\"{}\"",
                        targetDate, attemptNo, delayMs, ex.getErrorCode(), ex.getMessage());
                sleepQuietly(delayMs);
                delayMs = Math.round(delayMs * multiplier);

            } catch (RuntimeException ex) {
                Instant finishedAt = timeProvider.now();
                lastError = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                recordFailureAttempt(notificationId, attemptNo, startedAt, finishedAt,
                        false, "UNEXPECTED_ERROR", lastError);
                log.error("Unexpected error while sending daily notification date={} attemptNo={} error=\"{}\"",
                        targetDate, attemptNo, lastError, ex);
                break;
            }
        }

        final String finalError = lastError;
        transactionTemplate.executeWithoutResult(status -> {
            NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
            rec.markFailed(finalError, timeProvider.now());
            notificationRepository.save(rec);
        });

        return new NotificationExecutionResult(targetDate, recipient, NotificationStatus.FAILED,
                false, false, false, false, attemptsUsed, email.subject(),
                "Delivery failed: " + finalError);
    }

    private ClaimDecision claimNotification(LocalDate date,
                                            String recipient,
                                            NotificationChannel channel,
                                            String lockOwner,
                                            Duration staleThreshold) {
        return transactionTemplate.execute(status -> {
            Instant now = timeProvider.now();
            notificationRepository.insertIgnore(date, recipient, channel.name());
            NotificationRecord record = notificationRepository
                    .findByKeyForUpdate(date, recipient, channel)
                    .orElseThrow();

            if (record.isAlreadySent()) {
                return new ClaimDecision(ClaimOutcome.ALREADY_SENT, record);
            }
            if (record.isActivelyLocked(now, staleThreshold)) {
                return new ClaimDecision(ClaimOutcome.ACTIVE_LOCK, record);
            }
            if (record.getStatus() == NotificationStatus.PROCESSING) {
                log.warn("Reclaiming stale PROCESSING lock date={} previousOwner={} lockedAt={}",
                        date, record.getLockOwner(), record.getLockedAt());
            }
            record.claimForProcessing(lockOwner, now);
            notificationRepository.save(record);
            return new ClaimDecision(ClaimOutcome.CLAIMED, record);
        });
    }

    private QuoteView resolveQuoteForNotification(Long notificationId, LocalDate targetDate) {
        QuoteView existing = transactionTemplate.execute(status -> {
            NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
            MotivationalQuote q = rec.getQuote();
            return q != null ? new QuoteView(q.getId(), q.getQuoteText(), q.getAuthor()) : null;
        });
        if (existing != null) {
            return existing;
        }
        return quoteSelectionService.selectAndMarkUsed(targetDate);
    }

    private void recordSuccess(Long notificationId,
                               int attemptNo,
                               Instant startedAt,
                               Instant finishedAt,
                               String providerMessageId) {
        transactionTemplate.executeWithoutResult(status -> {
            NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
            attemptRepository.save(new NotificationAttempt(
                    rec, attemptNo, startedAt, finishedAt, true, false, null, null));
            rec.markSent(providerMessageId, finishedAt);
            notificationRepository.save(rec);
        });
    }

    private void recordFailureAttempt(Long notificationId,
                                      int attemptNo,
                                      Instant startedAt,
                                      Instant finishedAt,
                                      boolean transientFailure,
                                      String errorCode,
                                      String errorMessage) {
        transactionTemplate.executeWithoutResult(status -> {
            NotificationRecord rec = notificationRepository.findById(notificationId).orElseThrow();
            attemptRepository.save(new NotificationAttempt(
                    rec, attemptNo, startedAt, finishedAt, false, transientFailure, errorCode, errorMessage));
        });
    }

    private void sleepQuietly(long millis) {
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private enum ClaimOutcome {
        CLAIMED,
        ALREADY_SENT,
        ACTIVE_LOCK
    }

    private record ClaimDecision(ClaimOutcome outcome, NotificationRecord record) {}
}
