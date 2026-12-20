package com.planly.notifier.infrastructure.config;

import com.planly.notifier.domain.enums.NotificationChannel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String timezone,
        @NotNull ScheduleProperties schedule,
        @NotNull NotificationProperties notification,
        @NotNull ResourcesProperties resources
) {
    public record ScheduleProperties(
            @NotBlank String defaultSlug
    ) {}

    public record NotificationProperties(
            boolean enabled,
            String recipient,
            String fromAddress,
            @NotBlank String fromName,
            @Min(1) int maxAttempts,
            @Min(100) long initialRetryDelayMs,
            double retryBackoffMultiplier,
            @Min(1) int staleLockMinutes,
            @NotNull NotificationChannel channel,
            boolean dryRun
    ) {}

    public record ResourcesProperties(
            @NotBlank String catalogPath
    ) {}
}
