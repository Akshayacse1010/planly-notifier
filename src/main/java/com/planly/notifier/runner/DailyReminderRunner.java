package com.planly.notifier.runner;

import com.planly.notifier.application.dto.NotificationExecutionResult;
import com.planly.notifier.application.service.DailyNotificationService;
import com.planly.notifier.domain.enums.NotificationStatus;
import java.time.LocalDate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Dedicated entry point for Render Cron Job execution (and local CLI testing).
 * Runs with {@code spring.profiles.active=cron} and {@code spring.main.web-application-type=none}.
 *
 * Supported optional arguments:
 *   --reminder.date=YYYY-MM-DD   Override target date (defaults to today in Asia/Kolkata)
 *   --reminder.dry-run=true      Compose and validate email without sending via SMTP
 */
@Component
@Profile("cron")
public class DailyReminderRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(DailyReminderRunner.class);

    private final DailyNotificationService notificationService;
    private volatile int exitCode = 0;

    public DailyReminderRunner(DailyNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @Override
    public void run(ApplicationArguments args) {
        LocalDate overrideDate = null;
        if (args.containsOption("reminder.date")) {
            String raw = args.getOptionValues("reminder.date").get(0);
            overrideDate = LocalDate.parse(raw.trim());
        }
        boolean dryRun = args.containsOption("reminder.dry-run")
                && Boolean.parseBoolean(args.getOptionValues("reminder.dry-run").get(0));

        log.info("Starting daily reminder cron execution overrideDate={} dryRun={}", overrideDate, dryRun);
        try {
            NotificationExecutionResult result = notificationService.sendDailyReminder(overrideDate, dryRun);
            log.info("Cron execution finished status={} date={} deliveredNow={} skippedDuplicate={} skippedActiveLock={} attempts={} message=\"{}\"",
                    result.status(), result.date(), result.deliveredNow(),
                    result.skippedDuplicate(), result.skippedActiveLock(),
                    result.attemptCount(), result.message());

            this.exitCode = (result.status() == NotificationStatus.FAILED) ? 1 : 0;
        } catch (Exception ex) {
            log.error("Cron execution aborted with error: {}", ex.getMessage(), ex);
            this.exitCode = 1;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
