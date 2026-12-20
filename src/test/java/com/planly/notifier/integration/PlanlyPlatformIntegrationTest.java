package com.planly.notifier.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.icegreen.greenmail.configuration.GreenMailConfiguration;
import com.icegreen.greenmail.junit5.GreenMailExtension;
import com.icegreen.greenmail.util.ServerSetupTest;
import com.planly.notifier.application.dto.NotificationExecutionResult;
import com.planly.notifier.application.dto.UpdateTaskCompletionRequest;
import com.planly.notifier.application.service.DailyEmailComposer;
import com.planly.notifier.application.service.DailyNotificationService;
import com.planly.notifier.application.service.NotificationChannelRegistry;
import com.planly.notifier.application.service.QuoteSelectionService;
import com.planly.notifier.application.service.ScheduleImportService;
import com.planly.notifier.application.service.ScheduleQueryService;
import com.planly.notifier.domain.enums.NotificationChannel;
import com.planly.notifier.domain.enums.NotificationStatus;
import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import com.planly.notifier.domain.exception.NotificationDeliveryException;
import com.planly.notifier.domain.exception.ScheduleValidationException;
import com.planly.notifier.domain.model.NotificationRecord;
import com.planly.notifier.domain.port.NotificationSender;
import com.planly.notifier.domain.port.TimeProvider;
import com.planly.notifier.infrastructure.config.AppProperties;
import com.planly.notifier.infrastructure.persistence.*;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("api")
@Testcontainers
class PlanlyPlatformIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("planly_test")
            .withUsername("test")
            .withPassword("test");

    @RegisterExtension
    static GreenMailExtension greenMail = new GreenMailExtension(ServerSetupTest.SMTP)
            .withConfiguration(GreenMailConfiguration.aConfig().withUser("sender@example.com", "secret"))
            .withPerMethodLifecycle(false);

    @DynamicPropertySource
    static void registerProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.mail.host", () -> "127.0.0.1");
        registry.add("spring.mail.port", () -> ServerSetupTest.SMTP.getPort());
        registry.add("spring.mail.username", () -> "sender@example.com");
        registry.add("spring.mail.password", () -> "secret");
        registry.add("spring.mail.properties.mail.smtp.starttls.enable", () -> "false");
        registry.add("spring.mail.properties.mail.smtp.starttls.required", () -> "false");
        registry.add("app.notification.from-address", () -> "sender@example.com");
        registry.add("app.notification.recipient", () -> "student@example.com");
        registry.add("app.notification.initial-retry-delay-ms", () -> "100");
        registry.add("app.notification.retry-backoff-multiplier", () -> "1.0");
    }

    @Autowired ScheduleImportService importService;
    @Autowired ScheduleQueryService queryService;
    @Autowired DailyNotificationService notificationService;
    @Autowired QuoteSelectionService quoteSelectionService;
    @Autowired DailyEmailComposer emailComposer;
    @Autowired StudyScheduleRepository scheduleRepository;
    @Autowired SprintRepository sprintRepository;
    @Autowired PlanDayRepository planDayRepository;
    @Autowired StudyTaskRepository taskRepository;
    @Autowired NotificationRecordRepository notificationRepository;
    @Autowired NotificationAttemptRepository attemptRepository;
    @Autowired MotivationalQuoteRepository quoteRepository;
    @Autowired TimeProvider timeProvider;
    @Autowired AppProperties appProperties;
    @Autowired TransactionTemplate transactionTemplate;
    @Autowired MockMvc mockMvc;

    private String realPlanlyJson;

    @BeforeEach
    void cleanDb() throws IOException {
        realPlanlyJson = new ClassPathResource("sample-planly-schedule.json")
                .getContentAsString(StandardCharsets.UTF_8);
        attemptRepository.deleteAll();
        notificationRepository.deleteAll();
        taskRepository.deleteAll();
        planDayRepository.deleteAll();
        sprintRepository.deleteAll();
        scheduleRepository.deleteAll();
        try {
            greenMail.purgeEmailFromAllMailboxes();
        } catch (Exception ignored) {
        }
    }

    @Test
    void importsRealScheduleIdempotentlyAndPreservesAppCompletionHistory() {
        var first = importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        assertThat(first.sprintsUpserted()).isEqualTo(10);
        assertThat(first.daysUpserted()).isEqualTo(68);
        assertThat(first.tasksCreated()).isEqualTo(152);
        assertThat(first.tasksUpdated()).isEqualTo(0);
        assertThat(first.linksResolved()).isGreaterThanOrEqualTo(40);
        assertThat(first.totalEstimatedMinutes()).isEqualTo(3269);

        // Mark one task completed in our app
        var day1 = queryService.findDailyPlan(LocalDate.of(2026, 12, 20)).orElseThrow();
        assertThat(day1.sprintNo()).isEqualTo(1);
        assertThat(day1.planDayNo()).isEqualTo(1);
        assertThat(day1.totalTasks()).isEqualTo(3);
        assertThat(day1.totalEstimatedMinutes()).isEqualTo(55);

        Long firstTaskId = day1.tasks().get(0).id();
        queryService.updateTaskCompletion(firstTaskId,
                new UpdateTaskCompletionRequest(TaskCompletionStatus.COMPLETED, "Solved in O(n)"));

        // Re-import the same schedule — zero duplicates, completion state preserved!
        var modified = realPlanlyJson.replace("\"est_minutes\": 22", "\"est_minutes\": 30");
        var second = importService.importSchedule(ScheduleSourceType.PLANLY, modified);
        assertThat(second.tasksCreated()).isEqualTo(0);
        assertThat(second.tasksUpdated()).isEqualTo(152);
        assertThat(taskRepository.count()).isEqualTo(152);

        var reloadedDay1 = queryService.findDailyPlan(LocalDate.of(2026, 12, 20)).orElseThrow();
        var reloadedTask = reloadedDay1.tasks().get(0);
        assertThat(reloadedTask.estimatedMinutes()).isEqualTo(30);
        assertThat(reloadedTask.completionStatus()).isEqualTo(TaskCompletionStatus.COMPLETED);
        assertThat(reloadedTask.notes()).isEqualTo("Solved in O(n)");
    }

    @Test
    void invalidImportRollsBackWithoutCorruptingExistingSchedule() {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        assertThat(taskRepository.count()).isEqualTo(152);

        String invalidPayload = "{\"slug\":\"dsa-revision-short\",\"roadmap\":[{\"sprint_id\":1,\"sprint_no\":1}]}";
        assertThatThrownBy(() -> importService.importSchedule(ScheduleSourceType.PLANLY, invalidPayload))
                .isInstanceOf(ScheduleValidationException.class);

        assertThat(taskRepository.count()).isEqualTo(152);
        assertThat(scheduleRepository.count()).isEqualTo(1);
    }

    @Test
    void sendsRealSmtpEmailOnceAndPreventsDuplicatesOnRetry() throws Exception {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        LocalDate date = LocalDate.of(2026, 12, 20);

        NotificationExecutionResult first = notificationService.sendDailyReminder(date, false);
        assertThat(first.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(first.deliveredNow()).isTrue();
        assertThat(first.skippedDuplicate()).isFalse();
        assertThat(first.attemptCount()).isEqualTo(1);

        MimeMessage[] received = greenMail.getReceivedMessages();
        assertThat(received).hasSize(1);
        assertThat(received[0].getSubject()).isEqualTo("Your TUF DSA Plan \u2013 December 20");

        // Second run on the same date must be an idempotent no-op!
        NotificationExecutionResult second = notificationService.sendDailyReminder(date, false);
        assertThat(second.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(second.deliveredNow()).isFalse();
        assertThat(second.skippedDuplicate()).isTrue();
        assertThat(greenMail.getReceivedMessages()).hasSize(1);

        var persisted = notificationRepository
                .findByNotificationDateAndRecipientAndChannel(date, "student@example.com", NotificationChannel.EMAIL)
                .orElseThrow();
        assertThat(persisted.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(persisted.getSentAt()).isNotNull();
        assertThat(attemptRepository.findByNotificationIdOrderByAttemptNoAsc(persisted.getId())).hasSize(1);
    }

    @Test
    void skipsWhenActiveProcessingLockExists() {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        LocalDate date = LocalDate.of(2026, 12, 21);

        NotificationRecord locked = new NotificationRecord(date, "student@example.com", NotificationChannel.EMAIL, Instant.now());
        locked.claimForProcessing("other-worker", Instant.now());
        notificationRepository.save(locked);

        NotificationExecutionResult res = notificationService.sendDailyReminder(date, false);
        assertThat(res.status()).isEqualTo(NotificationStatus.PROCESSING);
        assertThat(res.skippedActiveLock()).isTrue();
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    @Test
    void retriesTransientFailureAndMarksSentAfterAcceptance() {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        AtomicInteger calls = new AtomicInteger(0);

        NotificationSender flakySender = new NotificationSender() {
            @Override
            public NotificationChannel channel() { return NotificationChannel.EMAIL; }

            @Override
            public DeliveryReceipt send(NotificationMessage message) {
                if (calls.incrementAndGet() == 1) {
                    throw new NotificationDeliveryException("Temporary 421 error", true, "SMTP_421");
                }
                return new DeliveryReceipt("<msg-retry-ok>");
            }
        };

        var retryService = new DailyNotificationService(
                queryService,
                quoteSelectionService,
                emailComposer,
                new NotificationChannelRegistry(List.of(flakySender)),
                notificationRepository,
                attemptRepository,
                quoteRepository,
                timeProvider,
                appProperties,
                transactionTemplate
        );

        LocalDate date = LocalDate.of(2026, 12, 22);
        NotificationExecutionResult result = retryService.sendDailyReminder(date, false);

        assertThat(result.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(result.deliveredNow()).isTrue();
        assertThat(result.attemptCount()).isEqualTo(2);
        assertThat(calls.get()).isEqualTo(2);

        var rec = notificationRepository
                .findByNotificationDateAndRecipientAndChannel(date, "student@example.com", NotificationChannel.EMAIL)
                .orElseThrow();
        var attempts = attemptRepository.findByNotificationIdOrderByAttemptNoAsc(rec.getId());
        assertThat(attempts).hasSize(2);
        assertThat(attempts.get(0).isSuccess()).isFalse();
        assertThat(attempts.get(0).isTransientError()).isTrue();
        assertThat(attempts.get(1).isSuccess()).isTrue();
    }

    @Test
    void permanentFailureStopsImmediatelyAndMarksFailed() {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        AtomicInteger calls = new AtomicInteger(0);

        NotificationSender authFailSender = new NotificationSender() {
            @Override
            public NotificationChannel channel() { return NotificationChannel.EMAIL; }

            @Override
            public DeliveryReceipt send(NotificationMessage message) {
                calls.incrementAndGet();
                throw new NotificationDeliveryException("Bad credentials", false, "SMTP_AUTH_FAILED");
            }
        };

        var failingService = new DailyNotificationService(
                queryService, quoteSelectionService, emailComposer,
                new NotificationChannelRegistry(List.of(authFailSender)),
                notificationRepository, attemptRepository, quoteRepository,
                timeProvider, appProperties, transactionTemplate
        );

        LocalDate date = LocalDate.of(2026, 12, 23);
        NotificationExecutionResult result = failingService.sendDailyReminder(date, false);

        assertThat(result.status()).isEqualTo(NotificationStatus.FAILED);
        assertThat(result.attemptCount()).isEqualTo(1);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void rotatesQuotesWithoutRepeatingConsecutively() {
        var q1 = quoteSelectionService.selectAndMarkUsed(LocalDate.of(2026, 12, 20));
        var q2 = quoteSelectionService.selectAndMarkUsed(LocalDate.of(2026, 12, 21));
        var q3 = quoteSelectionService.selectAndMarkUsed(LocalDate.of(2026, 12, 22));

        assertThat(q1.id()).isNotEqualTo(q2.id());
        assertThat(q2.id()).isNotEqualTo(q3.id());
        assertThat(q1.id()).isNotEqualTo(q3.id());
    }

    @Test
    void marksSkippedNoTasksWhenDateIsOutsideSchedule() {
        importService.importSchedule(ScheduleSourceType.PLANLY, realPlanlyJson);
        NotificationExecutionResult result = notificationService.sendDailyReminder(LocalDate.of(2027, 6, 1), false);
        assertThat(result.status()).isEqualTo(NotificationStatus.SKIPPED_NO_TASKS);
        assertThat(greenMail.getReceivedMessages()).isEmpty();
    }

    @Test
    void restApiSupportsPreviewImportDailyPlanHistoryAndValidationErrors() throws Exception {
        // Preview without persisting
        mockMvc.perform(post("/api/v1/schedules/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(realPlanlyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sprintCount").value(10))
                .andExpect(jsonPath("$.dayCount").value(68))
                .andExpect(jsonPath("$.taskCount").value(152))
                .andExpect(jsonPath("$.totalEstimatedMinutes").value(3269));
        assertThat(scheduleRepository.count()).isZero();

        // Import
        mockMvc.perform(post("/api/v1/schedules/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(realPlanlyJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tasksCreated").value(152));

        // Daily plan
        mockMvc.perform(get("/api/v1/schedules/daily").param("date", "2026-12-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sprintNo").value(1))
                .andExpect(jsonPath("$.planDayNo").value(1))
                .andExpect(jsonPath("$.totalEstimatedMinutes").value(55))
                .andExpect(jsonPath("$.tasks.length()").value(3));

        // Email preview
        mockMvc.perform(get("/api/v1/notifications/preview").param("date", "2026-12-20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasTasks").value(true))
                .andExpect(jsonPath("$.subject").value("Your TUF DSA Plan \u2013 December 20"));

        // Validation error returns RFC 7807 ProblemDetail
        mockMvc.perform(post("/api/v1/schedules/import")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid Schedule Payload"));

        // Health endpoint
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }
}
