package com.planly.notifier.domain.model;

import com.planly.notifier.domain.enums.ScheduleSourceType;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "study_schedules",
        uniqueConstraints = @UniqueConstraint(name = "uq_schedule_source_slug", columnNames = {"source_type", "external_slug"}))
public class StudySchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 32)
    private ScheduleSourceType sourceType;

    @Column(name = "external_slug", nullable = false, length = 160)
    private String externalSlug;

    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    @Column(name = "status", nullable = false, length = 40)
    private String status;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "initial_completion_date")
    private LocalDate initialCompletionDate;

    @Column(name = "current_completion_date")
    private LocalDate currentCompletionDate;

    @Column(name = "total_est_minutes", nullable = false)
    private int totalEstMinutes;

    @Column(name = "last_imported_at", nullable = false)
    private Instant lastImportedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "schedule", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @OrderBy("sprintNo ASC")
    private List<Sprint> sprints = new ArrayList<>();

    protected StudySchedule() {
    }

    public StudySchedule(ScheduleSourceType sourceType,
                         String externalSlug,
                         String displayName,
                         String status,
                         LocalDate startDate,
                         LocalDate initialCompletionDate,
                         LocalDate currentCompletionDate,
                         int totalEstMinutes,
                         Instant now) {
        this.sourceType = sourceType;
        this.externalSlug = externalSlug;
        this.displayName = displayName;
        this.status = status;
        this.startDate = startDate;
        this.initialCompletionDate = initialCompletionDate;
        this.currentCompletionDate = currentCompletionDate;
        this.totalEstMinutes = totalEstMinutes;
        this.lastImportedAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateMetadata(String displayName,
                               String status,
                               LocalDate startDate,
                               LocalDate initialCompletionDate,
                               LocalDate currentCompletionDate,
                               int totalEstMinutes,
                               Instant now) {
        this.displayName = displayName;
        this.status = status;
        this.startDate = startDate;
        this.initialCompletionDate = initialCompletionDate;
        this.currentCompletionDate = currentCompletionDate;
        this.totalEstMinutes = totalEstMinutes;
        this.lastImportedAt = now;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public ScheduleSourceType getSourceType() { return sourceType; }
    public String getExternalSlug() { return externalSlug; }
    public String getDisplayName() { return displayName; }
    public String getStatus() { return status; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getInitialCompletionDate() { return initialCompletionDate; }
    public LocalDate getCurrentCompletionDate() { return currentCompletionDate; }
    public int getTotalEstMinutes() { return totalEstMinutes; }
    public Instant getLastImportedAt() { return lastImportedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<Sprint> getSprints() { return Collections.unmodifiableList(sprints); }
}
