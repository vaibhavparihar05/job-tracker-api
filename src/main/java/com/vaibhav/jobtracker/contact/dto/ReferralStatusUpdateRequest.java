package com.vaibhav.jobtracker.contact.dto;

import com.vaibhav.jobtracker.contact.ReferralStatus;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Quick referral-status move; optionally stamps last-contacted / follow-up. */
public record ReferralStatusUpdateRequest(
        @NotNull(message = "Referral status is required")
        ReferralStatus referralStatus,

        LocalDate lastContactedDate,

        LocalDate followUpDate) {
}
