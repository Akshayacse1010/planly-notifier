package com.planly.notifier.infrastructure.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.planly.notifier.domain.enums.ScheduleSourceType;
import com.planly.notifier.domain.exception.ScheduleValidationException;
import com.planly.notifier.domain.port.ScheduleParser.ParsedSchedule;
import com.planly.notifier.domain.port.ScheduleParser.ParsedTask;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class PlanlyJsonScheduleParserTest {

    private PlanlyJsonScheduleParser parser;

    @BeforeEach
    void setUp() {
        parser = new PlanlyJsonScheduleParser(new ObjectMapper());
    }

    @Test
    void parsesRealPlanlyScheduleWithValidatedCounts() throws IOException {
        String raw = new ClassPathResource("sample-planly-schedule.json")
                .getContentAsString(StandardCharsets.UTF_8);

        ParsedSchedule parsed = parser.parse(raw);

        assertThat(parsed.sourceType()).isEqualTo(ScheduleSourceType.PLANLY);
        assertThat(parsed.externalSlug()).isEqualTo("dsa-revision-short");
        assertThat(parsed.displayName()).isEqualTo("DSA revision short");
        assertThat(parsed.startDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(parsed.currentCompletionDate()).isEqualTo(LocalDate.of(2027, 2, 25));
        assertThat(parsed.sprints()).hasSize(10);
        assertThat(parsed.totalDays()).isEqualTo(68);
        assertThat(parsed.totalTasks()).isEqualTo(152);
        assertThat(parsed.totalEstMinutes()).isEqualTo(3269);
        assertThat(parsed.warnings()).isEmpty();

        // Day 1 tasks check
        var day1 = parsed.sprints().get(0).days().get(0);
        assertThat(day1.calendarDate()).isEqualTo(LocalDate.of(2026, 12, 20));
        assertThat(day1.planDayNo()).isEqualTo(1);
        assertThat(day1.tasks()).hasSize(3);
        assertThat(day1.estMinutes()).isEqualTo(55);

        // Trailing spaces trimmed from title while trailing hyphen in slug is preserved
        ParsedTask cards = parsed.sprints().get(0).days().get(1).tasks().get(1);
        assertThat(cards.title()).isEqualTo("Maximum Points You Can Obtain from Cards");
        assertThat(cards.contentSlug()).isEqualTo("maximum-points-you-can-obtain-from-cards-");
    }

    @Test
    void rejectsMalformedJson() {
        assertThatThrownBy(() -> parser.parse("{not valid json"))
                .isInstanceOf(ScheduleValidationException.class)
                .hasMessageContaining("Malformed Planly JSON");
    }

    @Test
    void rejectsBlankPayload() {
        assertThatThrownBy(() -> parser.parse("   "))
                .isInstanceOf(ScheduleValidationException.class);
    }

    @Test
    void rejectsMissingRoadmap() {
        assertThatThrownBy(() -> parser.parse("{\"slug\":\"test-plan\"}"))
                .isInstanceOf(ScheduleValidationException.class)
                .satisfies(ex -> assertThat(((ScheduleValidationException) ex).getErrors())
                        .anyMatch(e -> e.contains("roadmap")));
    }

    @Test
    void rejectsDuplicateTaskIdsAndCalendarDates() {
        String duplicateJson = """
                {
                  "slug": "dup-plan",
                  "roadmap": [{
                    "sprint_id": 1, "sprint_no": 1, "status": "active",
                    "planned_start_date": "2026-12-20", "planned_end_date": "2026-12-21",
                    "days": [
                      {
                        "day_id": 10, "plan_day_no": 1, "sprint_day_no": 1,
                        "calendar_date": "2026-12-20", "est_minutes": 10,
                        "tasks": [{"task_id": 99, "content_name": "Task A", "est_minutes": 10}]
                      },
                      {
                        "day_id": 11, "plan_day_no": 2, "sprint_day_no": 2,
                        "calendar_date": "2026-12-20", "est_minutes": 10,
                        "tasks": [{"task_id": 99, "content_name": "Task B", "est_minutes": 10}]
                      }
                    ]
                  }]
                }
                """;

        assertThatThrownBy(() -> parser.parse(duplicateJson))
                .isInstanceOf(ScheduleValidationException.class)
                .satisfies(ex -> {
                    var errors = ((ScheduleValidationException) ex).getErrors();
                    assertThat(errors).anyMatch(e -> e.contains("Duplicate task_id"));
                    assertThat(errors).anyMatch(e -> e.contains("Duplicate calendar_date"));
                });
    }

    @Test
    void emitsWarningWhenDeclaredMinutesDifferFromTaskSum() {
        String mismatchJson = """
                {
                  "slug": "warn-plan",
                  "header": {"display_name": "Warn Plan", "total_est_minutes": 999},
                  "roadmap": [{
                    "sprint_id": 1, "sprint_no": 1, "status": "active",
                    "planned_start_date": "2026-12-20", "planned_end_date": "2026-12-20",
                    "total_est_minutes": 50,
                    "days": [{
                      "day_id": 10, "plan_day_no": 1, "sprint_day_no": 1,
                      "calendar_date": "2026-12-20", "est_minutes": 40,
                      "tasks": [{"task_id": 1, "content_name": "Task A", "est_minutes": 25}]
                    }]
                  }]
                }
                """;

        ParsedSchedule parsed = parser.parse(mismatchJson);
        assertThat(parsed.totalEstMinutes()).isEqualTo(25);
        assertThat(parsed.warnings()).hasSize(3);
    }
}
