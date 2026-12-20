package com.planly.notifier.domain.model;

import com.planly.notifier.domain.enums.LinkResolutionStatus;
import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "study_tasks",
        uniqueConstraints = @UniqueConstraint(name = "uq_task_schedule_external", columnNames = {"schedule_id", "external_task_id"}))
public class StudyTask {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private StudySchedule schedule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_day_id", nullable = false)
    private PlanDay planDay;

    @Column(name = "external_task_id", nullable = false)
    private long externalTaskId;

    @Column(name = "content_id")
    private Long contentId;

    @Column(name = "title", nullable = false, length = 300)
    private String title;

    @Column(name = "content_slug", length = 300)
    private String contentSlug;

    @Column(name = "content_type", length = 64)
    private String contentType;

    @Column(name = "route_subject", length = 64)
    private String routeSubject;

    @Column(name = "subject_slug", length = 160)
    private String subjectSlug;

    @Column(name = "est_minutes", nullable = false)
    private int estMinutes;

    @Column(name = "source_status", nullable = false, length = 40)
    private String sourceStatus;

    @Column(name = "source_actual_minutes", nullable = false)
    private int sourceActualMinutes;

    @Column(name = "is_revision", nullable = false)
    private boolean revision;

    @Column(name = "is_carried_forward", nullable = false)
    private boolean carriedForward;

    @Column(name = "is_backlog", nullable = false)
    private boolean backlog;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    // Application-side completion tracking (strictly independent of source_status)
    @Enumerated(EnumType.STRING)
    @Column(name = "app_completion_status", nullable = false, length = 32)
    private TaskCompletionStatus appCompletionStatus = TaskCompletionStatus.NOT_STARTED;

    @Column(name = "app_completed_at")
    private Instant appCompletedAt;

    @Column(name = "app_notes")
    private String appNotes;

    // Resolved problem resource link
    @Column(name = "problem_url", length = 600)
    private String problemUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "problem_source", length = 32)
    private ResourceSource problemSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "link_status", nullable = false, length = 32)
    private LinkResolutionStatus linkStatus = LinkResolutionStatus.UNLINKED;

    @Column(name = "link_verified_title", length = 300)
    private String linkVerifiedTitle;

    @Column(name = "link_resolved_at")
    private Instant linkResolvedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected StudyTask() {
    }

    public StudyTask(StudySchedule schedule,
                     PlanDay planDay,
                     long externalTaskId,
                     Long contentId,
                     String title,
                     String contentSlug,
                     String contentType,
                     String routeSubject,
                     String subjectSlug,
                     int estMinutes,
                     String sourceStatus,
                     int sourceActualMinutes,
                     boolean revision,
                     boolean carriedForward,
                     boolean backlog,
                     int sortOrder,
                     Instant now) {
        this.schedule = schedule;
        this.planDay = planDay;
        this.externalTaskId = externalTaskId;
        this.contentId = contentId;
        this.title = title;
        this.contentSlug = contentSlug;
        this.contentType = contentType;
        this.routeSubject = routeSubject;
        this.subjectSlug = subjectSlug;
        this.estMinutes = estMinutes;
        this.sourceStatus = sourceStatus;
        this.sourceActualMinutes = sourceActualMinutes;
        this.revision = revision;
        this.carriedForward = carriedForward;
        this.backlog = backlog;
        this.sortOrder = sortOrder;
        this.appCompletionStatus = TaskCompletionStatus.NOT_STARTED;
        this.linkStatus = LinkResolutionStatus.UNLINKED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /**
     * Updates schedule metadata from an external re-import WITHOUT overwriting
     * application-side completion state or notes.
     */
    public void updateFromImport(PlanDay planDay,
                                 Long contentId,
                                 String title,
                                 String contentSlug,
                                 String contentType,
                                 String routeSubject,
                                 String subjectSlug,
                                 int estMinutes,
                                 String sourceStatus,
                                 int sourceActualMinutes,
                                 boolean revision,
                                 boolean carriedForward,
                                 boolean backlog,
                                 int sortOrder,
                                 Instant now) {
        this.planDay = planDay;
        this.contentId = contentId;
        this.title = title;
        this.contentSlug = contentSlug;
        this.contentType = contentType;
        this.routeSubject = routeSubject;
        this.subjectSlug = subjectSlug;
        this.estMinutes = estMinutes;
        this.sourceStatus = sourceStatus;
        this.sourceActualMinutes = sourceActualMinutes;
        this.revision = revision;
        this.carriedForward = carriedForward;
        this.backlog = backlog;
        this.sortOrder = sortOrder;
        this.updatedAt = now;
    }

    public void updateAppCompletion(TaskCompletionStatus status, String notes, Instant now) {
        this.appCompletionStatus = status;
        if (status == TaskCompletionStatus.COMPLETED) {
            if (this.appCompletedAt == null) {
                this.appCompletedAt = now;
            }
        } else {
            this.appCompletedAt = null;
        }
        if (notes != null) {
            this.appNotes = notes.isBlank() ? null : notes.trim();
        }
        this.updatedAt = now;
    }

    public void applyResolvedLink(String url, ResourceSource source, String verifiedTitle, Instant now) {
        this.problemUrl = url;
        this.problemSource = source;
        this.linkVerifiedTitle = verifiedTitle;
        this.linkStatus = LinkResolutionStatus.RESOLVED;
        this.linkResolvedAt = now;
        this.updatedAt = now;
    }

    public void clearLink(Instant now) {
        this.problemUrl = null;
        this.problemSource = null;
        this.linkVerifiedTitle = null;
        this.linkStatus = LinkResolutionStatus.UNLINKED;
        this.linkResolvedAt = null;
        this.updatedAt = now;
    }

    public boolean isLinkResolved() {
        return this.linkStatus == LinkResolutionStatus.RESOLVED && this.problemUrl != null;
    }

    public Long getId() { return id; }
    public StudySchedule getSchedule() { return schedule; }
    public PlanDay getPlanDay() { return planDay; }
    public long getExternalTaskId() { return externalTaskId; }
    public Long getContentId() { return contentId; }
    public String getTitle() { return title; }
    public String getContentSlug() { return contentSlug; }
    public String getContentType() { return contentType; }
    public String getRouteSubject() { return routeSubject; }
    public String getSubjectSlug() { return subjectSlug; }
    public int getEstMinutes() { return estMinutes; }
    public String getSourceStatus() { return sourceStatus; }
    public int getSourceActualMinutes() { return sourceActualMinutes; }
    public boolean isRevision() { return revision; }
    public boolean isCarriedForward() { return carriedForward; }
    public boolean isBacklog() { return backlog; }
    public int getSortOrder() { return sortOrder; }
    public TaskCompletionStatus getAppCompletionStatus() { return appCompletionStatus; }
    public Instant getAppCompletedAt() { return appCompletedAt; }
    public String getAppNotes() { return appNotes; }
    public String getProblemUrl() { return problemUrl; }
    public ResourceSource getProblemSource() { return problemSource; }
    public LinkResolutionStatus getLinkStatus() { return linkStatus; }
    public String getLinkVerifiedTitle() { return linkVerifiedTitle; }
    public Instant getLinkResolvedAt() { return linkResolvedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
