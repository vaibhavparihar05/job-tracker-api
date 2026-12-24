package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import java.util.Map;

public record StatsResponse(
        long totalApplications,
        Map<ApplicationStatus, Long> byStatus,
        long followUpsDue) {
}
