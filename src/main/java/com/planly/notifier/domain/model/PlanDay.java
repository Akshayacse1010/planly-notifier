package com.planly.notifier.domain.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Entity
@Table(name = "plan_days",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_plan_day_schedule_external", columnNames = {"schedule_id", "external_day_id"}),
                @UniqueConstraint(name = "uq_plan_day_schedule_date", columnNames = {"schedule_id", "calendar_date"})
        })
public class PlanDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private StudySchedule schedule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sprint_id", nullable = false)
    private Sprint sprint;

    @Column(name = "external_day_id", nullable = false)
    private long externalDayId;

    @Column(name = "plan_day_no", nullable = false)
    private int planDayNo;

    @Column(name = "sprint_day_no", nullable = false)
    private int sprintDayNo;

    @Column(name = "calendar_date", nullable = false)
    private LocalDate calendarDate;

    @Column(name = "source_status", nullable = false, length = 40)
    private String sourceStatus;

    @Column(name = "is_catch_up_day", nullable = false)
    private boolean catchUpDay;

    @Column(name = "est_minutes", nullable = false)
    private int estMinutes;

    @Column(name = "tasks_total", nullable = false)
    private int tasksTotal;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "planDay", fetch = FetchType.LAZY)
    @OrderBy("sortOrder ASC, id ASC")
    private List<StudyTask> tasks = new ArrayList<>();

    protected PlanDay() {
    }

    public PlanDay(StudySchedule schedule,
                   Sprint sprint,
                   long externalDayId,
                   int planDayNo,
                   int sprintDayNo,
                   LocalDate calendarDate,
                   String sourceStatus,
                   boolean catchUpDay,
                   int estMinutes,
                   int tasksTotal,
                   Instant now) {
        this.schedule = schedule;
        this.sprint = sprint;
        this.externalDayId = externalDayId;
        this.planDayNo = planDayNo;
        this.sprintDayNo = sprintDayNo;
        this.calendarDate = calendarDate;
        this.sourceStatus = sourceStatus;
        this.catchUpDay = catchUpDay;
        this.estMinutes = estMinutes;
        this.tasksTotal = tasksTotal;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void updateFromImport(Sprint sprint,
                                 int planDayNo,
                                 int sprintDayNo,
                                 LocalDate calendarDate,
                                 String sourceStatus,
                                 boolean catchUpDay,
                                 int estMinutes,
                                 int tasksTotal,
                                 Instant now) {
        this.sprint = sprint;
        this.planDayNo = planDayNo;
        this.sprintDayNo = sprintDayNo;
        this.calendarDate = calendarDate;
        this.sourceStatus = sourceStatus;
        this.catchUpDay = catchUpDay;
        this.estMinutes = estMinutes;
        this.tasksTotal = tasksTotal;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public StudySchedule getSchedule() { return schedule; }
    public Sprint getSprint() { return sprint; }
    public long getExternalDayId() { return externalDayId; }
    public int getPlanDayNo() { return planDayNo; }
    public int getSprintDayNo() { return sprintDayNo; }
    public LocalDate getCalendarDate() { return calendarDate; }
    public String getSourceStatus() { return sourceStatus; }
    public boolean isCatchUpDay() { return catchUpDay; }
    public int getEstMinutes() { return estMinutes; }
    public int getTasksTotal() { return tasksTotal; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public List<StudyTask> getTasks() { return Collections.unmodifiableList(tasks); }
}
