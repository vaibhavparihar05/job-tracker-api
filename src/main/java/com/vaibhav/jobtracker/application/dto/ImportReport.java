package com.vaibhav.jobtracker.application.dto;

import java.util.List;

/**
 * Result of a CSV import. When {@code dryRun} is true nothing was saved and
 * {@code imported} is the number of rows that would be imported.
 */
public record ImportReport(
        boolean dryRun,
        int totalRows,
        int imported,
        int skippedDuplicates,
        List<RowError> errors) {

    public record RowError(int row, String message) {
    }
}
