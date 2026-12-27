package com.vaibhav.jobtracker.contact.dto;

import com.vaibhav.jobtracker.contact.ReferralStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record ContactRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 150, message = "Name must be at most 150 characters")
        String name,

        @Size(max = 150, message = "Company must be at most 150 characters")
        String company,

        @Size(max = 150, message = "Title must be at most 150 characters")
        String title,

        @Email(message = "Email must be a valid address")
        @Size(max = 255, message = "Email must be at most 255 characters")
        String email,

        @Pattern(regexp = "^$|^https?://.+", message = "LinkedIn URL must start with http:// or https://")
        @Size(max = 1000, message = "LinkedIn URL must be at most 1000 characters")
        String linkedinUrl,

        @Size(max = 150, message = "Relationship must be at most 150 characters")
        String relationship,

        ReferralStatus referralStatus,

        LocalDate lastContactedDate,

        LocalDate followUpDate,

        /** Optional linked application; must belong to the owner when set. */
        Long applicationId,

        @Size(max = 5000, message = "Notes must be at most 5000 characters")
        String notes) {
}
