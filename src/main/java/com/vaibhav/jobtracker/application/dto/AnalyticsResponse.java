package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Analytics snapshot for the owner's applications.
 *
 * <p>Honest-label note: the funnel is derived from <em>current</em> statuses
 * only — there is no status-history table, so an application that was
 * rejected after interviewing counts in the total but cannot be credited to
 * the screening/interview stages it passed through. Rates are therefore a
 * floor, not a true historical conversion. The {@code note} field says so
 * in the payload itself.
 */
public record AnalyticsResponse(
        Instant generatedAt,
        long totalApplications,
        Funnel funnel,
        List<WeekBucket> applicationsPerWeek,
        List<LocationCount> topLocations,
        SalaryStats salary,
        long staleCount,
        List<StaleApplication> staleApplications,
        String note) {

    /** Reached-stage counts plus stage-to-stage conversion (null when the denominator is 0). */
    public record Funnel(
            long applied,
            long screening,
            long interview,
            long offer,
            Double appliedToScreeningRate,
            Double screeningToInterviewRate,
            Double interviewToOfferRate,
            Double appliedToOfferRate) {
    }

    /** One ISO week (Monday start) in the trailing 8-week window, zero-filled. */
    public record WeekBucket(LocalDate weekStart, long count) {
    }

    public record LocationCount(String location, long count) {
    }

    /** Medians/extremes over applications that actually carry salary figures. */
    public record SalaryStats(
            long withSalaryMin,
            BigDecimal medianSalaryMin,
            long withSalaryMax,
            BigDecimal medianSalaryMax,
            BigDecimal lowestSalaryMin,
            BigDecimal highestSalaryMax) {
    }

    /** Active application untouched for 14+ days (by updatedAt). */
    public record StaleApplication(
            Long id,
            String company,
            String role,
            ApplicationStatus status,
            Instant updatedAt,
            long daysSinceUpdate) {
    }
}
