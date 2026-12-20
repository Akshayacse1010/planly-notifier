package com.planly.notifier.api.controller;

import com.planly.notifier.application.dto.EmailPreviewResponse;
import com.planly.notifier.application.dto.NotificationExecutionResult;
import com.planly.notifier.application.dto.NotificationHistoryResponse;
import com.planly.notifier.application.dto.SendTestEmailRequest;
import com.planly.notifier.application.service.DailyNotificationService;
import com.planly.notifier.application.service.NotificationQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "Preview daily reminder emails, send test emails, and inspect delivery history")
public class NotificationController {

    private final DailyNotificationService notificationService;
    private final NotificationQueryService queryService;

    public NotificationController(DailyNotificationService notificationService,
                                  NotificationQueryService queryService) {
        this.notificationService = notificationService;
        this.queryService = queryService;
    }

    @GetMapping("/preview")
    @Operation(summary = "Preview today's reminder email content without sending or modifying quote rotation")
    public EmailPreviewResponse previewEmail(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return notificationService.preview(date);
    }

    @PostMapping("/send-test")
    @Operation(summary = "Trigger a test reminder email immediately (set forceResend=true to bypass daily idempotency without affecting the daily record)")
    public ResponseEntity<NotificationExecutionResult> sendTestEmail(
            @Valid @RequestBody(required = false) SendTestEmailRequest request) {
        SendTestEmailRequest effective = request != null ? request : new SendTestEmailRequest(null, null, false);
        NotificationExecutionResult result = notificationService.sendManualTest(
                effective.date(), effective.recipient(), effective.forceResend());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/history")
    @Operation(summary = "Retrieve notification delivery history with per-attempt details")
    public List<NotificationHistoryResponse> getHistory(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return queryService.getHistory(date);
    }
}
