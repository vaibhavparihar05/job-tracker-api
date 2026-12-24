package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import com.vaibhav.jobtracker.application.JobApplication;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record JobApplicationResponse(
        Long id,
        String company,
        String role,
        String location,
        String jobUrl,
        ApplicationStatus status,
        LocalDate appliedDate,
        LocalDate followUpDate,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    public static JobApplicationResponse from(JobApplication application) {
        return new JobApplicationResponse(
                application.getId(),
                application.getCompany(),
                application.getRole(),
                application.getLocation(),
                application.getJobUrl(),
                application.getStatus(),
                application.getAppliedDate(),
                application.getFollowUpDate(),
                application.getSalaryMin(),
                application.getSalaryMax(),
                application.getNotes(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }
}
