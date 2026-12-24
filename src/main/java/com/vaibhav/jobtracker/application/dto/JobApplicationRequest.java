package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record JobApplicationRequest(
        @NotBlank(message = "Company is required")
        @Size(max = 150, message = "Company must be at most 150 characters")
        String company,

        @NotBlank(message = "Role is required")
        @Size(max = 150, message = "Role must be at most 150 characters")
        String role,

        @Size(max = 150, message = "Location must be at most 150 characters")
        String location,

        @Size(max = 1000, message = "Job URL must be at most 1000 characters")
        @Pattern(regexp = "^$|^https?://.+", message = "Job URL must start with http:// or https://")
        String jobUrl,

        ApplicationStatus status,

        LocalDate appliedDate,

        LocalDate followUpDate,

        @DecimalMin(value = "0", message = "Salary minimum cannot be negative")
        BigDecimal salaryMin,

        @DecimalMin(value = "0", message = "Salary maximum cannot be negative")
        BigDecimal salaryMax,

        @Size(max = 5000, message = "Notes must be at most 5000 characters")
        String notes) {
}
