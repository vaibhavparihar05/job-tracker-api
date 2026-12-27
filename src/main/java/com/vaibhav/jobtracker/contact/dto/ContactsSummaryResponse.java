package com.vaibhav.jobtracker.contact.dto;

import com.vaibhav.jobtracker.contact.ReferralStatus;
import java.util.List;
import java.util.Map;

/**
 * Contacts overview: every contact plus referral-pipeline counts and the
 * follow-ups due (followUpDate today or earlier, excluding DECLINED /
 * REFERRED where the ask is settled).
 */
public record ContactsSummaryResponse(
        List<ContactResponse> contacts,
        Map<ReferralStatus, Long> byReferralStatus,
        long followUpsDue,
        long linkedToApplication,
        String note) {
}
