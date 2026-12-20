package com.planly.notifier.application.service;

import com.planly.notifier.application.dto.DailyPlanResponse;
import com.planly.notifier.application.dto.TaskResponse;
import com.planly.notifier.application.service.QuoteSelectionService.QuoteView;
import com.planly.notifier.domain.enums.ResourceSource;
import com.planly.notifier.domain.enums.TaskCompletionStatus;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Pure email content composer. Decoupled from SMTP transport and quote selection persistence.
 */
@Component
public class DailyEmailComposer {

    private static final DateTimeFormatter SUBJECT_DATE_FORMAT =
            DateTimeFormatter.ofPattern("MMMM d", Locale.ENGLISH);
    private static final DateTimeFormatter FULL_DATE_FORMAT =
            DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH);

    public ComposedEmail compose(DailyPlanResponse plan, QuoteView quote) {
        String subject = "Your TUF DSA Plan \u2013 " + plan.date().format(SUBJECT_DATE_FORMAT);
        String plainText = buildPlainText(plan, quote);
        String html = buildHtml(plan, quote);
        return new ComposedEmail(subject, plainText, html);
    }

    private String buildPlainText(DailyPlanResponse plan, QuoteView quote) {
        StringBuilder sb = new StringBuilder();
        sb.append("Good morning!\n\n");
        sb.append("Date: ").append(plan.date().format(FULL_DATE_FORMAT))
                .append(" (").append(plan.timezone()).append(")\n");
        sb.append("Sprint ").append(plan.sprintNo())
                .append(" \u2022 Plan Day ").append(plan.planDayNo())
                .append(" (Sprint Day ").append(plan.sprintDayNo()).append(")\n\n");
        sb.append("Today's preparation schedule:\n\n");

        int index = 1;
        for (TaskResponse task : plan.tasks()) {
            sb.append(index++).append(". ")
                    .append(task.title())
                    .append(" \u2014 ")
                    .append(formatMinutes(task.estimatedMinutes()));
            if (task.completionStatus() == TaskCompletionStatus.COMPLETED) {
                sb.append(" [Completed]");
            }
            if (task.revision()) {
                sb.append(" [Revision]");
            }
            if (task.carriedForward()) {
                sb.append(" [Carried Forward]");
            }
            if (task.backlog()) {
                sb.append(" [Backlog]");
            }
            sb.append('\n');

            if (task.problemUrl() != null && !task.problemUrl().isBlank()) {
                sb.append("   Problem link (").append(sourceLabel(task.problemSource())).append("): ")
                        .append(task.problemUrl()).append('\n');
            } else {
                sb.append("   Problem link: Not yet linked\n");
            }
            sb.append('\n');
        }

        sb.append("Total estimated time: ").append(formatMinutes(plan.totalEstimatedMinutes())).append(".\n\n");
        sb.append("Today's motivation:\n\n");
        sb.append("\"").append(quote.text()).append("\"\n");
        if (quote.author() != null && !quote.author().isBlank()) {
            sb.append("\u2014 ").append(quote.author()).append('\n');
        }
        sb.append("\nHave a productive day!\n");
        return sb.toString();
    }

    private String buildHtml(DailyPlanResponse plan, QuoteView quote) {
        StringBuilder tasksHtml = new StringBuilder();
        int index = 1;
        for (TaskResponse task : plan.tasks()) {
            String badges = buildBadgesHtml(task);
            String linkHtml;
            if (task.problemUrl() != null && !task.problemUrl().isBlank()) {
                linkHtml = "<a href=\"" + escapeAttr(task.problemUrl())
                        + "\" target=\"_blank\" rel=\"noopener noreferrer\" "
                        + "style=\"color:#2563eb;text-decoration:none;font-weight:600;\">"
                        + escapeHtml(sourceLabel(task.problemSource())) + " \u2197</a>";
            } else {
                linkHtml = "<span style=\"color:#94a3b8;font-style:italic;\">Link pending verification</span>";
            }

            tasksHtml.append("""
                    <tr>
                      <td style="padding:14px 16px;border-bottom:1px solid #e2e8f0;vertical-align:top;">
                        <div style="font-size:15px;font-weight:600;color:#0f172a;line-height:1.4;">
                          %d. %s %s
                        </div>
                        <div style="margin-top:6px;font-size:13px;color:#475569;">
                          <span style="display:inline-block;background:#f1f5f9;color:#334155;padding:2px 8px;border-radius:12px;font-weight:500;margin-right:10px;">
                            %s
                          </span>
                          %s
                        </div>
                      </td>
                    </tr>
                    """.formatted(
                    index++,
                    escapeHtml(task.title()),
                    badges,
                    escapeHtml(formatMinutes(task.estimatedMinutes())),
                    linkHtml
            ));
        }

        String authorHtml = (quote.author() != null && !quote.author().isBlank())
                ? "<div style=\"margin-top:6px;font-size:13px;color:#64748b;font-weight:600;\">\u2014 " + escapeHtml(quote.author()) + "</div>"
                : "";

        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width,initial-scale=1.0">
                  <title>%s</title>
                </head>
                <body style="margin:0;padding:0;background-color:#f8fafc;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,Helvetica,Arial,sans-serif;color:#0f172a;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background-color:#f8fafc;padding:24px 12px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:600px;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;">
                          <tr>
                            <td style="background:#0f172a;padding:24px 28px;color:#ffffff;">
                              <div style="font-size:12px;letter-spacing:0.08em;text-transform:uppercase;color:#93c5fd;font-weight:700;">
                                TUF+ Planly Daily Reminder
                              </div>
                              <h1 style="margin:8px 0 4px 0;font-size:22px;font-weight:700;color:#ffffff;">
                                Good morning!
                              </h1>
                              <div style="font-size:14px;color:#cbd5e1;">
                                %s &bull; Sprint %d &bull; Plan Day %d (Sprint Day %d)
                              </div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:20px 28px 8px 28px;">
                              <div style="font-size:14px;font-weight:700;color:#334155;text-transform:uppercase;letter-spacing:0.04em;margin-bottom:10px;">
                                Today's Preparation Schedule (%d %s)
                              </div>
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="border:1px solid #e2e8f0;border-radius:8px;overflow:hidden;">
                                %s
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:16px 28px;">
                              <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background:#eff6ff;border-radius:8px;padding:12px 16px;">
                                <tr>
                                  <td style="font-size:14px;color:#1e3a8a;font-weight:600;">
                                    Total estimated study time: %s
                                  </td>
                                  <td align="right" style="font-size:13px;color:#1d4ed8;">
                                    %d/%d done
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:8px 28px 24px 28px;">
                              <div style="border-left:3px solid #2563eb;padding:10px 14px;background:#f8fafc;border-radius:0 6px 6px 0;">
                                <div style="font-size:11px;text-transform:uppercase;letter-spacing:0.06em;color:#64748b;font-weight:700;margin-bottom:4px;">
                                  Today's Motivation
                                </div>
                                <div style="font-size:14px;font-style:italic;color:#1e293b;line-height:1.5;">
                                  &ldquo;%s&rdquo;
                                </div>
                                %s
                              </div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:16px 28px;background:#f1f5f9;font-size:12px;color:#64748b;text-align:center;">
                              Have a productive day! &bull; %s (%s)
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(
                escapeHtml("Your TUF DSA Plan – " + plan.date().format(SUBJECT_DATE_FORMAT)),
                escapeHtml(plan.date().format(FULL_DATE_FORMAT)),
                plan.sprintNo(),
                plan.planDayNo(),
                plan.sprintDayNo(),
                plan.totalTasks(),
                plan.totalTasks() == 1 ? "task" : "tasks",
                tasksHtml,
                escapeHtml(formatMinutes(plan.totalEstimatedMinutes())),
                plan.completedTasks(),
                plan.totalTasks(),
                escapeHtml(quote.text()),
                authorHtml,
                escapeHtml(plan.scheduleName()),
                escapeHtml(plan.timezone())
        );
    }

    private String buildBadgesHtml(TaskResponse task) {
        StringBuilder sb = new StringBuilder();
        if (task.completionStatus() == TaskCompletionStatus.COMPLETED) {
            sb.append(badge("Completed", "#dcfce7", "#166534"));
        }
        if (task.revision()) {
            sb.append(badge("Revision", "#fef3c7", "#92400e"));
        }
        if (task.carriedForward()) {
            sb.append(badge("Carried Forward", "#fee2e2", "#991b1b"));
        }
        if (task.backlog()) {
            sb.append(badge("Backlog", "#e0e7ff", "#3730a3"));
        }
        return sb.toString();
    }

    private String badge(String label, String bg, String fg) {
        return "<span style=\"display:inline-block;margin-left:6px;padding:1px 7px;border-radius:10px;"
                + "font-size:11px;font-weight:600;background:" + bg + ";color:" + fg + ";\">"
                + escapeHtml(label) + "</span>";
    }

    static String sourceLabel(ResourceSource source) {
        if (source == null) {
            return "Problem";
        }
        return switch (source) {
            case TUF -> "Take U Forward";
            case LEETCODE -> "LeetCode";
            case MANUAL -> "Problem Link";
        };
    }

    static String formatMinutes(int minutes) {
        return minutes == 1 ? "1 minute" : minutes + " minutes";
    }

    private static String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private static String escapeAttr(String value) {
        return escapeHtml(value);
    }

    public record ComposedEmail(String subject, String plainTextBody, String htmlBody) {}
}
