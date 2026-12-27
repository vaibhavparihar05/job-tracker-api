package com.vaibhav.jobtracker.prep.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PrepChecklistItemRequest(
        @NotBlank(message = "Label is required")
        @Size(max = 300, message = "Label must be at most 300 characters")
        String label,

        Boolean done) {
}
