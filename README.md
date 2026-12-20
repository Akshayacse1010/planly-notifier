# Planly Notification Platform

A production-quality **Java 17 / Spring Boot 3 / PostgreSQL** backend that ingests exported TUF+ Planly DSA preparation schedules and reliably delivers daily reminder emails at **08:00 AM Asia/Kolkata (02:30 UTC)** via **Gmail SMTP** — designed to run as a stateless **Render Cron Job** (zero always-running web server needed) while also offering a REST API mode for schedule management, completion tracking, previews, and auditing.

No TUF login, scraping, browser automation, or session cookies are used anywhere in this project.

---

## 1. Validated Schedule Baseline

The supplied Planly JSON (`data/planly-schedule.json`, slug `dsa-revision-short`) was parsed and audited directly:

| Metric | Value |
| --- | --- |
| Sprints | **10** (Sprints 1–9: 7 days each; Sprint 10: 5 days) |
| Calendar days | **68** contiguous days (0 gaps, 0 empty days) |
| Date range | **2026-12-20** through **2027-02-25** |
| Individual DSA tasks | **152** unique `task_id` / `content_id` entries |
| Total estimated time | **3,269 minutes** (exact match across task sums, day sums, sprint sums, and `header.total_est_minutes`) |
| Flags present in initial JSON | `is_revision=false`, `is_carried_forward=false`, `is_backlog=false` (persisted for future re-imports) |
| Verified problem links bundled | **152/152 TUF** (`takeuforward.org/practice/dsa/...`) + **4 LeetCode** fallback entries (zero invented URLs) |

> **Data quirk discovered during inspection:** Several Planly titles contain leading/trailing whitespace (e.g., `" Max Consecutive Ones III"`, `"Maximum Points You Can Obtain from Cards "`) and several TUF slugs end with `-` or contain typos (e.g., `sudoko-solver`, `maximum-points-you-can-obtain-from-cards-`). The parser trims incidental title whitespace while preserving `content_slug` verbatim, and the resolver **only** assigns URLs verified in `problem-links-catalog.json` (leaving unverified problems honestly `UNLINKED`).

---

## 2. Architecture Overview

Modular monolith with clean separation between domain rules, application orchestration, infrastructure adapters, and delivery entry points (`api` vs `cron`):

```
src/main/java/com/planly/notifier/
├── domain/          # Core entities, enums, exceptions, and port interfaces (Strategy/Clock/Resolver)
│   ├── enums/       # NotificationChannel, NotificationStatus, ResourceSource, TaskCompletionStatus, ...
│   ├── exception/   # DomainException, ScheduleValidationException, NotificationDeliveryException, ...
│   ├── model/       # StudySchedule, Sprint, PlanDay, StudyTask, MotivationalQuote, NotificationRecord, NotificationAttempt
│   └── port/        # NotificationSender, ScheduleParser, ProblemResourceResolver, TimeProvider
├── application/     # Use cases, DTOs, transaction orchestration
│   ├── dto/         # Immutable Java record request/response DTOs
│   └── service/     # ScheduleImportService, ScheduleQueryService, QuoteSelectionService,
│                    # ProblemLinkResolutionService, DailyEmailComposer, DailyNotificationService,
│                    # NotificationChannelRegistry, ScheduleParserRegistry, NotificationQueryService
├── infrastructure/  # PostgreSQL/JPA, Gmail SMTP, Planly JSON parser, link catalog, timezone clock, config
│   ├── config/      # AppProperties (@ConfigurationProperties), OpenApiConfig
│   ├── ingestion/   # PlanlyJsonScheduleParser
│   ├── notification/# GmailSmtpEmailSender
│   ├── persistence/ # Spring Data JPA repositories (incl. atomic insert-ignore & FOR UPDATE lock)
│   ├── resources/   # VerifiedCatalogProblemResourceResolver
│   └── time/        # SystemTimeProvider (explicit Asia/Kolkata ZoneId)
├── api/             # REST controllers & RFC 7807 ProblemDetail handler (@ConditionalOnWebApplication)
│   ├── controller/  # ScheduleController, TaskController, NotificationController
│   └── exception/   # GlobalExceptionHandler
└── runner/          # DailyReminderRunner (@Profile("cron"), non-web ApplicationRunner + ExitCodeGenerator)
```

### Dual Execution Modes (Same JAR & Docker Image)

| Mode | Profile | Web Server | Purpose |
| --- | --- | --- | --- |
| **API Mode** | `SPRING_PROFILES_ACTIVE=api` | Enabled (port `8080`) | Import/preview schedules, inspect daily tasks, update completion status, preview emails, send test emails, inspect delivery history, Swagger UI |
| **Cron Job Mode** | `SPRING_PROFILES_ACTIVE=cron` | **Disabled** (`web-application-type=none`) | Execute daily reminder once, record outcome in PostgreSQL, exit cleanly (`0` on success/duplicate-skip/no-tasks, `1` on failure) |

### Why a Render Cron Job Beats an Always-Running Spring Boot `@Scheduled` Server

1. **Cost & efficiency:** Sending one email per day takes ~3–5 seconds of compute. Keeping a JVM web service alive 24/7 wastes memory and idle compute solely to sleep 99.99% of the day.
2. **Sleep immunity:** Free/starter PaaS web services often spin down when idle, silently missing `@Scheduled` triggers unless externally pinged. A Cron Job is explicitly invoked on schedule at `02:30 UTC` (`30 2 * * *`).
3. **Fault isolation & observability:** Each day runs in a fresh process with an explicit exit code (`0`/`1`), isolated logs, and clean startup/shutdown — no memory leaks or stuck scheduler threads.
4. **Independence from your laptop:** Runs completely in the cloud even when your Mac is switched off.

---

## 3. Database Schema (Flyway + PostgreSQL)

```mermaid
erDiagram
    study_schedules ||--o{ sprints : contains
    study_schedules ||--o{ plan_days : schedules
    sprints ||--o{ plan_days : groups
    plan_days ||--o{ study_tasks : includes
    motivational_quotes ||--o{ notifications : inspires
    notifications ||--o{ notification_attempts : records

    study_schedules {
        bigserial id PK
        varchar source_type
        varchar external_slug
        varchar display_name
        date start_date
        date current_completion_date
        int total_est_minutes
    }
    sprints {
        bigserial id PK
        bigint schedule_id FK
        bigint external_sprint_id
        int sprint_no
        date planned_start_date
        date planned_end_date
    }
    plan_days {
        bigserial id PK
        bigint schedule_id FK
        bigint sprint_id FK
        bigint external_day_id
        int plan_day_no
        int sprint_day_no
        date calendar_date
    }
    study_tasks {
        bigserial id PK
        bigint schedule_id FK
        bigint plan_day_id FK
        bigint external_task_id
        varchar title
        varchar content_slug
        int est_minutes
        varchar app_completion_status
        varchar problem_url
        varchar problem_source
        varchar link_status
    }
    motivational_quotes {
        bigserial id PK
        text quote_text
        varchar author
        int times_used
        date last_used_date
    }
    notifications {
        bigserial id PK
        date notification_date
        varchar recipient
        varchar channel
        varchar status
        int attempt_count
        timestamptz locked_at
        timestamptz sent_at
        varchar provider_message_id
    }
    notification_attempts {
        bigserial id PK
        bigint notification_id FK
        int attempt_no
        boolean success
        boolean transient_error
        varchar error_code
        text error_message
    }
```

Key constraints:
- `UNIQUE (source_type, external_slug)` on `study_schedules`
- `UNIQUE (schedule_id, external_task_id)` on `study_tasks` — prevents duplicate tasks on re-import
- `UNIQUE (notification_date, recipient, channel)` on `notifications` — enforces one daily notification per date/recipient/channel

---

## 4. Reliability, Idempotency & Edge Cases

1. **Atomic claim & row locking:** Before sending, `DailyNotificationService` executes `INSERT ... ON CONFLICT DO NOTHING` followed by `SELECT ... FOR UPDATE` inside a short transaction.
   - If `status = SENT` → immediately returns idempotent no-op.
   - If `status = PROCESSING` and `locked_at` is newer than `NOTIFICATION_STALE_LOCK_MINUTES` (default 10m) → aborts so concurrent executions never double-send.
   - Otherwise transitions to `PROCESSING`, records `lock_owner` and `locked_at`, and commits **before** calling SMTP.
2. **SMTP outside the DB lock:** Network latency or SMTP timeouts never hold PostgreSQL row locks or transactions open.
3. **Transient retry with exponential backoff:** Temporary SMTP errors (timeouts, connection resets, `4xx` deferrals) are retried up to `NOTIFICATION_MAX_ATTEMPTS` (default 3) with configurable backoff. Permanent errors (`535` auth failure, `550`/`553`/`554` rejections) stop immediately. Every attempt is persisted in `notification_attempts`.
4. **Strict post-acceptance marking:** A notification is marked `SENT` **only** after `JavaMailSender.send(mimeMessage)` returns without error.
5. **Unavoidable crash window (SMTP `250 OK` → crash before DB commit):**
   In distributed systems without two-phase commit across SMTP and PostgreSQL, there is a narrow at-least-once edge case: if Gmail accepts the email (`250 OK`) and the JVM/container is killed *before* the `UPDATE notifications SET status='SENT'` commits, the row stays in `PROCESSING` until the stale-lock lease expires (10 min). A subsequent retry after lease expiration could send a duplicate.
   **How this design minimizes it:**
   - The `SENT` update commits immediately in a minimal dedicated transaction the instant `mailSender.send()` returns.
   - Every email carries a deterministic `X-Planly-Correlation-Id` header and its SMTP `Message-ID` is persisted for auditability.
   - A conservative stale-lock lease (10 minutes) prevents premature reclaims during transient slowness, and reclaim events emit a `WARN` log.

---

## 5. REST API Reference (API Mode)

Swagger UI is available at `http://localhost:8080/swagger-ui.html` and OpenAPI JSON at `/v3/api-docs`.

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/v1/schedules/preview` | Validate & preview Planly JSON without writing to DB |
| `POST` | `/api/v1/schedules/preview-file` | Same as above via multipart file upload (`file`) |
| `POST` | `/api/v1/schedules/import` | Validate & idempotently import Planly JSON into PostgreSQL |
| `POST` | `/api/v1/schedules/import-file` | Same as above via multipart file upload (`file`) |
| `GET` | `/api/v1/schedules` | Overall schedule overview & sprint summaries |
| `GET` | `/api/v1/schedules/daily?date=YYYY-MM-DD` | Tasks for a date (defaults to today in `Asia/Kolkata`) |
| `PATCH` | `/api/v1/tasks/{taskId}/completion` | Update app-side completion status & notes (preserved on re-import) |
| `PUT` | `/api/v1/tasks/{taskId}/resource-link` | Assign/update a verified TUF or LeetCode URL for a task |
| `POST` | `/api/v1/tasks/resolve-links` | Re-run batch link resolution against `problem-links-catalog.json` |
| `GET` | `/api/v1/notifications/preview?date=YYYY-MM-DD` | Preview subject, plain text, and HTML without sending |
| `POST` | `/api/v1/notifications/send-test` | Trigger a test email (`forceResend=true` bypasses daily record without modifying it) |
| `GET` | `/api/v1/notifications/history?date=YYYY-MM-DD` | Notification delivery history with per-attempt trace |
| `GET` | `/actuator/health` | Application & DB health check |

---

## 6. Environment Variables

See `.env.example` for the full list:

| Variable | Required | Default | Description |
| --- | --- | --- | --- |
| `DATABASE_URL` | Yes (prod) | `jdbc:postgresql://localhost:5432/planly_notifier` | PostgreSQL JDBC URL (use `?sslmode=require` on Render) |
| `DATABASE_USERNAME` | Yes (prod) | `planly` | PostgreSQL username |
| `DATABASE_PASSWORD` | Yes (prod) | `planly` | PostgreSQL password |
| `MAIL_USERNAME` | Yes (send) | — | Gmail address (e.g., `you@gmail.com`) |
| `MAIL_PASSWORD` | Yes (send) | — | 16-character Gmail **App Password** |
| `REMINDER_EMAIL_TO` | Yes (send) | — | Recipient email address |
| `APP_TIMEZONE` | No | `Asia/Kolkata` | Explicit timezone for date selection |
| `DEFAULT_SCHEDULE_SLUG` | No | `dsa-revision-short` | Default schedule slug to query |
| `SPRING_PROFILES_ACTIVE` | No | `api` (local) / `cron` (Docker) | Execution mode |
| `NOTIFICATION_DRY_RUN` | No | `false` | Compose & log without sending email |
| `NOTIFICATION_MAX_ATTEMPTS` | No | `3` | Retry count for transient SMTP errors |
| `NOTIFICATION_STALE_LOCK_MINUTES` | No | `10` | Lease duration before reclaiming stale `PROCESSING` rows |

---

## 7. Gmail SMTP Setup (App Password)

1. Enable **2-Step Verification** on your Google Account (`myaccount.google.com/security`).
2. Visit **App Passwords** (`myaccount.google.com/apppasswords`).
3. Create an app password named `Planly Notifier` and copy the 16-character value (without spaces).
4. Set `MAIL_USERNAME`, `MAIL_PASSWORD`, and `REMINDER_EMAIL_TO` via environment variables (never commit `.env` or hardcode secrets).

---

## 8. Local Development & Testing

### Start PostgreSQL
```bash
docker compose up -d postgres
```

### Run API Mode Locally
```bash
cp .env.example .env
# Edit .env with your Gmail App Password & recipient, then export vars:
set -a && source .env && set +a

mvn spring-boot:run -Dspring-boot.run.profiles=api
```

### Preview & Import Your Planly Schedule
```bash
# Preview (no DB writes)
curl -X POST http://localhost:8080/api/v1/schedules/preview \
  -H "Content-Type: application/json" \
  --data-binary @data/planly-schedule.json | jq .

# Import (idempotent)
curl -X POST http://localhost:8080/api/v1/schedules/import \
  -H "Content-Type: application/json" \
  --data-binary @data/planly-schedule.json | jq .

# Preview today's email (or pass ?date=2026-12-20)
curl "http://localhost:8080/api/v1/notifications/preview?date=2026-12-20" | jq -r .plainTextBody
```

### Execute the Cron Job Manually (No Waiting for 08:00 AM!)
```bash
# Dry run (no email sent)
mvn spring-boot:run -Dspring-boot.run.profiles=cron \
  -Dspring-boot.run.arguments="--reminder.date=2026-12-20 --reminder.dry-run=true"

# Real email send (requires MAIL_USERNAME, MAIL_PASSWORD, REMINDER_EMAIL_TO)
mvn spring-boot:run -Dspring-boot.run.profiles=cron \
  -Dspring-boot.run.arguments="--reminder.date=2026-12-20"
```

### Run Automated Tests
```bash
mvn verify
```
Runs JUnit 5 unit tests and **Testcontainers PostgreSQL 16 + GreenMail SMTP** integration tests (verifies Flyway migrations, real 152-task import, duplicate prevention, rollback, completion history preservation, IST boundaries, quote rotation, transient retries, permanent failure stop, active lock skipping, and REST APIs).

---

## 9. Deployment on Render (Cron Job + PostgreSQL)

1. Push this repository to GitHub.
2. In Render Dashboard → **New** → **Blueprint**, connect the repo containing `render.yaml`.
3. Render provisions:
   - **`planly-postgres`** (PostgreSQL database)
   - **`planly-daily-reminder`** (Docker Cron Job scheduled at `30 2 * * *` UTC = **08:00 AM IST**)
4. Set the secret environment variables on `planly-daily-reminder`:
   - `DATABASE_URL`: `jdbc:postgresql://<external-or-internal-host>:5432/planly_notifier?sslmode=require`
   - `MAIL_USERNAME`: your Gmail address
   - `MAIL_PASSWORD`: your 16-character Gmail App Password
   - `REMINDER_EMAIL_TO`: your destination email
5. **Initial data load:** Run the API locally pointed at Render's external PostgreSQL JDBC URL (`?sslmode=require`) once and call `POST /api/v1/schedules/import` with `data/planly-schedule.json` (Flyway creates all tables automatically).
6. **Manual trigger & monitoring:** In Render Dashboard → `planly-daily-reminder` → **Trigger Run**, then inspect execution logs for `status=SENT` (or `SKIPPED_NO_TASKS` / duplicate skip). Non-zero exit codes flag failed runs automatically.

---

### Free Alternative: GitHub Actions Cron + Neon PostgreSQL (`.github/workflows/daily-reminder.yml`)

Runs daily at `30 2 * * *` UTC (**08:00 AM IST**) at \$0/month, with one-click manual triggers via `workflow_dispatch` (optional `date` and `dry_run` inputs).

1. Create a free PostgreSQL database on [neon.tech](https://neon.tech).
2. In your GitHub repo → **Settings → Secrets and variables → Actions → New repository secret**, add:
   - `DATABASE_URL`: `jdbc:postgresql://<neon-host>/neondb?sslmode=require` (must start with `jdbc:`)
   - `DATABASE_USERNAME`
   - `DATABASE_PASSWORD`
   - `MAIL_USERNAME`
   - `MAIL_PASSWORD` (16-character Gmail App Password)
   - `REMINDER_EMAIL_TO`
3. Run the initial schedule import once against Neon (from your Mac, pointing `DATABASE_URL`/`USERNAME`/`PASSWORD` at Neon):
   ```bash
   mvn spring-boot:run -Dspring-boot.run.profiles=api
   curl -X POST http://localhost:8080/api/v1/schedules/import \
     -H "Content-Type: application/json" --data-binary @data/planly-schedule.json
   ```
   *(All 152 tasks resolve to verified TUF links automatically on import.)*
4. Test via GitHub → **Actions → Daily DSA Reminder → Run workflow**.

---

## 10. Status & Remaining Setup

- **Live Gmail SMTP delivery:** Confirmed working (real test email received).
- **Verified problem links:** **152/152** Planly tasks mapped to verified Take U Forward URLs (plus 4 LeetCode fallback entries). If you already imported before this update, call `POST /api/v1/tasks/resolve-links` to populate the remaining 105 tasks in your local DB.
- **Cloud automation:** Create your Neon PostgreSQL DB, add the 6 GitHub Secrets above, and import `data/planly-schedule.json` once into Neon (or deploy via `render.yaml` if you prefer Render Cron Jobs).

---

## 11. Future Extensibility

The architecture already exposes clean extension points (without premature over-engineering):
- **WhatsApp notifications:** Implement `NotificationSender` for `NotificationChannel.WHATSAPP` — `NotificationChannelRegistry` picks it up automatically.
- **Additional schedule providers:** Add a `ScheduleSourceType` and implement `ScheduleParser` — `ScheduleParserRegistry` registers it automatically.
- **Multiple recipients / unfinished-task reminders / weekly summaries / streaks:** Database schema tracks `recipient` per row, independent `app_completion_status`, `app_completed_at`, and `revision`/`carried_forward`/`backlog` flags.
