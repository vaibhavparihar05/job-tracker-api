package com.vaibhav.jobtracker.contact.dto;

import com.vaibhav.jobtracker.contact.Contact;
import com.vaibhav.jobtracker.contact.ReferralStatus;
import java.time.Instant;
import java.time.LocalDate;

public record ContactResponse(
        Long id,
        Long applicationId,
        String applicationCompany,
        String applicationRole,
        String name,
        String company,
        String title,
        String email,
        String linkedinUrl,
        String relationship,
        ReferralStatus referralStatus,
        LocalDate lastContactedDate,
        LocalDate followUpDate,
        String notes,
        Instant createdAt,
        Instant updatedAt) {

    public static ContactResponse from(Contact contact) {
        return new ContactResponse(
                contact.getId(),
                contact.getApplication() == null ? null : contact.getApplication().getId(),
                contact.getApplication() == null ? null : contact.getApplication().getCompany(),
                contact.getApplication() == null ? null : contact.getApplication().getRole(),
                contact.getName(),
                contact.getCompany(),
                contact.getTitle(),
                contact.getEmail(),
                contact.getLinkedinUrl(),
                contact.getRelationship(),
                contact.getReferralStatus(),
                contact.getLastContactedDate(),
                contact.getFollowUpDate(),
                contact.getNotes(),
                contact.getCreatedAt(),
                contact.getUpdatedAt());
    }
}
