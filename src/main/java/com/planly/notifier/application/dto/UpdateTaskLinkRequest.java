package com.planly.notifier.application.dto;

import com.planly.notifier.domain.enums.ResourceSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateTaskLinkRequest(
        @NotBlank(message = "url is required")
        @Size(max = 600)
        @Pattern(regexp = "^https?://.+", message = "url must start with http:// or https://")
        String url,
        @NotNull(message = "source is required")
        ResourceSource source,
        @Size(max = 300)
        String verifiedTitle
) {}
