-- Planly Notification Platform - Initial PostgreSQL Schema
-- Tracks imported study schedules, sprints, days, tasks, quotes, and idempotent notification records.

CREATE TABLE study_schedules (
    id                      BIGSERIAL PRIMARY KEY,
    source_type             VARCHAR(32)  NOT NULL,
    external_slug           VARCHAR(160) NOT NULL,
    display_name            VARCHAR(255) NOT NULL,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'active',
    start_date              DATE         NOT NULL,
    initial_completion_date DATE,
    current_completion_date DATE,
    total_est_minutes       INTEGER      NOT NULL DEFAULT 0,
    last_imported_at        TIMESTAMPTZ  NOT NULL,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_schedule_source_slug UNIQUE (source_type, external_slug),
    CONSTRAINT chk_schedule_total_minutes CHECK (total_est_minutes >= 0)
);

CREATE TABLE sprints (
    id                    BIGSERIAL PRIMARY KEY,
    schedule_id           BIGINT      NOT NULL REFERENCES study_schedules(id) ON DELETE CASCADE,
    external_sprint_id    BIGINT      NOT NULL,
    sprint_no             INTEGER     NOT NULL,
    status                VARCHAR(40) NOT NULL,
    planned_start_date    DATE        NOT NULL,
    planned_end_date      DATE        NOT NULL,
    initial_days_assigned INTEGER,
    actual_days_taken     INTEGER,
    total_est_minutes     INTEGER     NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_sprint_schedule_external UNIQUE (schedule_id, external_sprint_id),
    CONSTRAINT uq_sprint_schedule_no UNIQUE (schedule_id, sprint_no),
    CONSTRAINT chk_sprint_no CHECK (sprint_no > 0),
    CONSTRAINT chk_sprint_est_minutes CHECK (total_est_minutes >= 0)
);

CREATE TABLE plan_days (
    id              BIGSERIAL PRIMARY KEY,
    schedule_id     BIGINT      NOT NULL REFERENCES study_schedules(id) ON DELETE CASCADE,
    sprint_id       BIGINT      NOT NULL REFERENCES sprints(id) ON DELETE CASCADE,
    external_day_id BIGINT      NOT NULL,
    plan_day_no     INTEGER     NOT NULL,
    sprint_day_no   INTEGER     NOT NULL,
    calendar_date   DATE        NOT NULL,
    source_status   VARCHAR(40) NOT NULL DEFAULT 'not_started',
    is_catch_up_day BOOLEAN     NOT NULL DEFAULT FALSE,
    est_minutes     INTEGER     NOT NULL DEFAULT 0,
    tasks_total     INTEGER     NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_plan_day_schedule_external UNIQUE (schedule_id, external_day_id),
    CONSTRAINT uq_plan_day_schedule_date UNIQUE (schedule_id, calendar_date),
    CONSTRAINT chk_plan_day_no CHECK (plan_day_no > 0),
    CONSTRAINT chk_sprint_day_no CHECK (sprint_day_no > 0),
    CONSTRAINT chk_plan_day_est_minutes CHECK (est_minutes >= 0)
);

CREATE INDEX idx_plan_days_calendar_date ON plan_days(calendar_date);

CREATE TABLE study_tasks (
    id                    BIGSERIAL PRIMARY KEY,
    schedule_id           BIGINT       NOT NULL REFERENCES study_schedules(id) ON DELETE CASCADE,
    plan_day_id           BIGINT       NOT NULL REFERENCES plan_days(id) ON DELETE CASCADE,
    external_task_id      BIGINT       NOT NULL,
    content_id            BIGINT,
    title                 VARCHAR(300) NOT NULL,
    content_slug          VARCHAR(300),
    content_type          VARCHAR(64),
    route_subject         VARCHAR(64),
    subject_slug          VARCHAR(160),
    est_minutes           INTEGER      NOT NULL DEFAULT 0,
    source_status         VARCHAR(40)  NOT NULL DEFAULT 'not_started',
    source_actual_minutes INTEGER      NOT NULL DEFAULT 0,
    is_revision           BOOLEAN      NOT NULL DEFAULT FALSE,
    is_carried_forward    BOOLEAN      NOT NULL DEFAULT FALSE,
    is_backlog            BOOLEAN      NOT NULL DEFAULT FALSE,
    sort_order            INTEGER      NOT NULL DEFAULT 0,

    -- Application-side completion state (preserved independently across schedule re-imports)
    app_completion_status VARCHAR(32)  NOT NULL DEFAULT 'NOT_STARTED',
    app_completed_at      TIMESTAMPTZ,
    app_notes             TEXT,

    -- Resolved problem link (stored once to avoid daily external searches)
    problem_url           VARCHAR(600),
    problem_source        VARCHAR(32),
    link_status           VARCHAR(32)  NOT NULL DEFAULT 'UNLINKED',
    link_verified_title   VARCHAR(300),
    link_resolved_at      TIMESTAMPTZ,

    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),

    CONSTRAINT uq_task_schedule_external UNIQUE (schedule_id, external_task_id),
    CONSTRAINT chk_task_est_minutes CHECK (est_minutes >= 0),
    CONSTRAINT chk_task_app_status CHECK (
        app_completion_status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'SKIPPED')
    ),
    CONSTRAINT chk_task_link_status CHECK (
        link_status IN ('RESOLVED', 'UNLINKED')
    )
);

CREATE INDEX idx_study_tasks_plan_day ON study_tasks(plan_day_id, sort_order);
CREATE INDEX idx_study_tasks_slug ON study_tasks(content_slug);
CREATE INDEX idx_study_tasks_link_status ON study_tasks(link_status);

CREATE TABLE motivational_quotes (
    id             BIGSERIAL PRIMARY KEY,
    quote_text     TEXT         NOT NULL,
    author         VARCHAR(160),
    times_used     INTEGER      NOT NULL DEFAULT 0,
    last_used_date DATE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_motivational_quote_text UNIQUE (quote_text),
    CONSTRAINT chk_quote_times_used CHECK (times_used >= 0)
);

CREATE INDEX idx_quotes_rotation ON motivational_quotes(last_used_date NULLS FIRST, times_used ASC, id ASC);

CREATE TABLE notifications (
    id                 BIGSERIAL PRIMARY KEY,
    notification_date  DATE         NOT NULL,
    recipient          VARCHAR(320) NOT NULL,
    channel            VARCHAR(32)  NOT NULL,
    status             VARCHAR(32)  NOT NULL,
    subject            VARCHAR(300),
    sprint_no          INTEGER,
    plan_day_no        INTEGER,
    task_count         INTEGER      NOT NULL DEFAULT 0,
    total_est_minutes  INTEGER      NOT NULL DEFAULT 0,
    quote_id           BIGINT REFERENCES motivational_quotes(id),
    attempt_count      INTEGER      NOT NULL DEFAULT 0,
    lock_owner         VARCHAR(160),
    locked_at          TIMESTAMPTZ,
    sent_at            TIMESTAMPTZ,
    provider_message_id VARCHAR(255),
    last_error         TEXT,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_notification_date_recipient_channel UNIQUE (notification_date, recipient, channel),
    CONSTRAINT chk_notification_channel CHECK (channel IN ('EMAIL', 'WHATSAPP')),
    CONSTRAINT chk_notification_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'SENT', 'FAILED', 'SKIPPED_NO_TASKS')
    ),
    CONSTRAINT chk_notification_attempts CHECK (attempt_count >= 0)
);

CREATE INDEX idx_notifications_date_desc ON notifications(notification_date DESC, created_at DESC);
CREATE INDEX idx_notifications_status ON notifications(status);

CREATE TABLE notification_attempts (
    id              BIGSERIAL PRIMARY KEY,
    notification_id BIGINT      NOT NULL REFERENCES notifications(id) ON DELETE CASCADE,
    attempt_no      INTEGER     NOT NULL,
    started_at      TIMESTAMPTZ NOT NULL,
    finished_at     TIMESTAMPTZ NOT NULL,
    success         BOOLEAN     NOT NULL,
    transient_error BOOLEAN     NOT NULL DEFAULT FALSE,
    error_code      VARCHAR(100),
    error_message   TEXT,
    CONSTRAINT uq_notification_attempt_no UNIQUE (notification_id, attempt_no)
);

CREATE INDEX idx_notification_attempts_notification ON notification_attempts(notification_id, attempt_no);
