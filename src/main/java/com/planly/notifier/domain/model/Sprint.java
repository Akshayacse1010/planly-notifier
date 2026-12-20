package com.planly.notifier.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "sprints",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_sprint_schedule_external", columnNames = {"schedule_id", "external_sprint_id"}),
                @UniqueConstraint(name = "uq_sprint_schedule_no", columnNames = {"schedule_id", "sprint_no"})
        })
public class Sprint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private StudySchedule schedule;

    @Column(name = "external_sprint_id", nullable = false)
    private long externalSprintId;

    @Column(name = "sprint_no", nullable = false)
    private int sprintNo;

    @Column(name = "status", nullable = false, length = 40)
    private String status;

    @Column(name = "planned_start_date", nullable = false)
    private LocalDate plannedStartDate;

    @Column(name = "planned_end_date", nullable = false)
    private LocalDate plannedEndDate;

    @Column(name = "initial_days_assigned")
    private Integer initialDaysAssigned;

    @Column(name = "actual_days_taken")
    private Integer actualDaysTaken;

    @Column(name = "total_est_minutes", nullable = false)
    private int totalEstMinutes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "sprint", fetch = FetchType.LAZY)
    @OrderBy("calendarDate ASC")
    private List<PlanDay> days = new ArrayList<>();

    protected Sprint() {
    }

    public Sprint(StudySchedule schedule,
                  long externalSprintId,
                  int sprintNo,
                  String status,
                  LocalDate plannedStartDate,
                  LocalDate plannedEndDate,
                  Integer initialDaysAssigned,
                  Integer actualDaysTaken,
                  int totalEstMinutes,
                  Instant now) {
        this.schedule = schedule;
        this.externalSprintId = externalSprintId;
        this.sprintNo = sprintNo;
        this.status = status;
        this.plannedStartDate = plannedStartDate;
        this.plannedEndDate = plannedEndDate;
        this.initialDaysAssigned = initialDaysAssigned;
        this.actualDaysTaken = actualDaysTaken;
        this.totalEstMinutes = totalEstMinutes;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateFromImport(int sprintNo,
                                 String status,
                                 LocalDate plannedStartDate,
                                 LocalDate plannedEndDate,
                                 Integer initialDaysAssigned,
                                 Integer actualDaysTaken,
                                 int totalEstMinutes,
                                 Instant now) {
        this.sprintNo = sprintNo;
        this.status = status;
        this.plannedStartDate = plannedStartDate;
        this.plannedEndDate = plannedEndDate;
        this.initialDaysAssigned = initialDaysAssigned;
        this.actualDaysTaken = actualDaysTaken;
        this.totalEstMinutes = totalEstMinutes;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public StudySchedule getSchedule() { return schedule; }
    public long getExternalSprintId() { return externalSprintId; }
    public int getSprintNo() { return sprintNo; }
    public String getStatus() { return status; }
    public LocalDate getPlannedStartDate() { return plannedStartDate; }
    public LocalDate getPlannedEndDate() { return plannedEndDate; }
    public Integer getInitialDaysAssigned() { return initialDaysAssigned; }
    public Integer getActualDaysTaken() { return actualDaysTaken; }
    public int getTotalEstMinutes() { return totalEstMinutes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<PlanDay> getDays() { return Collections.unmodifiableList(days); }
}
