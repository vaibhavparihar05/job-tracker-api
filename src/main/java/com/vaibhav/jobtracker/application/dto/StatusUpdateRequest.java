package com.vaibhav.jobtracker.application.dto;

import com.vaibhav.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

public record StatusUpdateRequest(
        @NotNull(message = "Status is required")
        ApplicationStatus status) {
}
