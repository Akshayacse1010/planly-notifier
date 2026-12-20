package com.planly.notifier.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.planly.notifier.application.dto.DailyPlanResponse;
import com.planly.notifier.application.dto.TaskResponse;
import com.planly.notifier.application.service.QuoteSelectionService.QuoteView;
import com.planly.notifier.domain.enums.LinkResolutionStatus;
import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class DailyEmailComposerTest {

    private final DailyEmailComposer composer = new DailyEmailComposer();

    @Test
    void composesExpectedSubjectPlainTextAndEscapedHtml() {
        DailyPlanResponse plan = new DailyPlanResponse(
                LocalDate.of(2026, 12, 20),
                "Asia/Kolkata",
                "dsa-revision-short",
                "DSA revision short",
                1, 1, 1, false,
                2, 0, 45,
                List.of(
                        new TaskResponse(1L, 101L, 561L, "Count subarrays with given sum",
                                "count-subarrays-with-given-sum", "Practice", 22, "not_started",
                                false, false, false, TaskCompletionStatus.NOT_STARTED, null, null,
                                "https://takeuforward.org/practice/dsa/count-subarrays-with-given-sum",
                                ResourceSource.TUF, LinkResolutionStatus.RESOLVED),
                        new TaskResponse(2L, 102L, 562L, "Problem <A & B>",
                                "problem-a-b", "Practice", 23, "not_started",
                                true, false, false, TaskCompletionStatus.NOT_STARTED, null, null,
                                null, null, LinkResolutionStatus.UNLINKED)
                )
        );

        var email = composer.compose(plan, new QuoteView(1L,
                "Great things are done by a series of small things brought together.",
                "Vincent van Gogh"));

        assertThat(email.subject()).isEqualTo("Your TUF DSA Plan \u2013 December 20");
        assertThat(email.plainTextBody())
                .contains("1. Count subarrays with given sum \u2014 22 minutes")
                .contains("https://takeuforward.org/practice/dsa/count-subarrays-with-given-sum")
                .contains("Total estimated time: 45 minutes.")
                .contains("Vincent van Gogh")
                .contains("[Revision]");

        assertThat(email.htmlBody())
                .contains("Sprint 1")
                .contains("Plan Day 1")
                .contains("Take U Forward")
                .contains("Link pending verification")
                .contains("Problem &lt;A &amp; B&gt;")
                .doesNotContain("Problem <A & B>");
    }

    @Test
    void omitsAuthorDashWhenQuoteAuthorIsUnknown() {
        DailyPlanResponse plan = new DailyPlanResponse(
                LocalDate.of(2026, 12, 21), "Asia/Kolkata", "dsa", "DSA",
                1, 2, 2, false, 1, 0, 15,
                List.of(new TaskResponse(1L, 1L, 1L, "Task", "task", "Practice", 15,
                        "not_started", false, false, false, TaskCompletionStatus.NOT_STARTED,
                        null, null, null, null, LinkResolutionStatus.UNLINKED))
        );

        var email = composer.compose(plan, new QuoteView(null, "Consistency compounds.", null));

        assertThat(email.plainTextBody()).contains("\"Consistency compounds.\"").doesNotContain("\u2014 null");
        assertThat(email.htmlBody()).contains("Consistency compounds.").doesNotContain("\u2014 ");
    }
}
