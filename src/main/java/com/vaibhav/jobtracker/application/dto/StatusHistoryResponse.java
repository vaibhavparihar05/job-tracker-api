package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import com.vaibhav.jobtracker.application.ApplicationStatusHistory;
import java.time.Instant;

/**
 * One status transition. {@code fromStatus} is null on the creation entry.
 * Applications that predate the status-history table (Flyway V3) have a
 * single backfilled entry at their creation time with the status they held
 * when V3 ran — earlier transitions were never recorded.
 */
public record StatusHistoryResponse(
        Long id,
        Long applicationId,
        ApplicationStatus fromStatus,
        ApplicationStatus toStatus,
        Instant changedAt) {

    public static StatusHistoryResponse from(ApplicationStatusHistory history) {
        return new StatusHistoryResponse(
                history.getId(),
                history.getApplication().getId(),
                history.getFromStatus(),
                history.getToStatus(),
                history.getChangedAt());
    }
}
