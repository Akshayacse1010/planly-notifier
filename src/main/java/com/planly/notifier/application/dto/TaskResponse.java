package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.LinkResolutionStatus;
import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import java.time.Instant;

public record TaskResponse(
        Long id,
        long externalTaskId,
        Long contentId,
        String title,
        String contentSlug,
        String contentType,
        int estimatedMinutes,
        String sourceStatus,
        boolean revision,
        boolean carriedForward,
        boolean backlog,
        TaskCompletionStatus completionStatus,
        Instant completedAt,
        String notes,
        String problemUrl,
        ResourceSource problemSource,
        LinkResolutionStatus linkStatus
) {}
