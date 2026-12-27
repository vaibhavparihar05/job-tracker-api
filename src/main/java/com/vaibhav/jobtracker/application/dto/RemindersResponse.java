package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Reminders digest for the owner's applications: what needs attention now,
 * grouped so the frontend (or an email job later) can render it directly.
 *
 * <p>Everything here is derived from stored fields only — follow-up dates,
 * current status and {@code updatedAt}. There is no interview-date field in
 * the schema, so the interview-stage list cannot say when an interview is;
 * the {@code note} field says so in the payload itself. Suggested actions
 * are fixed rule-based text (no AI, no external service) and nothing is
 * sent anywhere: this endpoint only reports.
 *
 * <p>Group lists are capped (see service); the {@code *Count} fields always
 * carry the true totals.
 */
public record RemindersResponse(
        Instant generatedAt,
        LocalDate today,
        long overdueCount,
        List<ReminderItem> overdue,
        long dueTodayCount,
        List<ReminderItem> dueToday,
        long dueNext7DaysCount,
        List<ReminderItem> dueNext7Days,
        long staleCount,
        List<StaleItem> stale,
        long interviewStageCount,
        List<ReminderItem> interviewStage,
        List<String> suggestedActions,
        String note) {

    /**
     * One application needing attention. {@code daysUntilFollowUp} is
     * negative when overdue, 0 when due today, positive when upcoming, and
     * null when no follow-up date is set (possible in the interview list).
     */
    public record ReminderItem(
            Long id,
            String company,
            String role,
            ApplicationStatus status,
            LocalDate followUpDate,
            Long daysUntilFollowUp,
            String suggestedAction) {
    }

    /** Active application untouched for 14+ days (same rule as analytics). */
    public record StaleItem(
            Long id,
            String company,
            String role,
            ApplicationStatus status,
            Instant updatedAt,
            long daysSinceUpdate,
            String suggestedAction) {
    }
}
