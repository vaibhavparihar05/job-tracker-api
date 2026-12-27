package com.vaibhav.jobtracker.contact;

import com.vaibhav.jobtracker.application.JobApplication;
import com.vaibhav.jobtracker.application.JobApplicationRepository;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.contact.dto.ContactRequest;
import com.vaibhav.jobtracker.contact.dto.ContactResponse;
import com.vaibhav.jobtracker.contact.dto.ContactsSummaryResponse;
import com.vaibhav.jobtracker.contact.dto.ReferralStatusUpdateRequest;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Networking contacts and referral tracking. Every lookup is owner-scoped,
 * and a linked application must also belong to the owner (another user's
 * application id is a 404, never a link). Referral status and dates are
 * self-reported; this app never messages contacts.
 */
@Service
public class ContactService {

    private final ContactRepository contactRepository;
    private final JobApplicationRepository applicationRepository;
    private final UserRepository userRepository;

    public ContactService(
            ContactRepository contactRepository,
            JobApplicationRepository applicationRepository,
            UserRepository userRepository) {
        this.contactRepository = contactRepository;
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public ContactsSummaryResponse summary(
            String ownerEmail, ReferralStatus status, String search) {
        AppUser owner = requireOwner(ownerEmail);
        List<Contact> all =
                contactRepository.findByOwnerIdOrderByFollowUpDateAscNameAsc(owner.getId());
        List<Contact> filtered = filter(all, status, search);
        return summarize(filtered, LocalDate.now());
    }

    /** Pure filtering, split out for unit tests. Search covers name/company/title. */
    static List<Contact> filter(List<Contact> contacts, ReferralStatus status, String search) {
        String needle = (search == null || search.isBlank())
                ? null
                : search.trim().toLowerCase(Locale.ROOT);
        return contacts.stream()
                .filter(c -> status == null || c.getReferralStatus() == status)
                .filter(c -> needle == null
                        || contains(c.getName(), needle)
                        || contains(c.getCompany(), needle)
                        || contains(c.getTitle(), needle))
                .toList();
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    /** Pure aggregation over the (already filtered) list, unit-testable. */
    static ContactsSummaryResponse summarize(List<Contact> contacts, LocalDate today) {
        Map<ReferralStatus, Long> byStatus = new EnumMap<>(ReferralStatus.class);
        for (ReferralStatus status : ReferralStatus.values()) {
            byStatus.put(status, 0L);
        }
        long followUpsDue = 0;
        long linked = 0;
        for (Contact contact : contacts) {
            byStatus.merge(contact.getReferralStatus(), 1L, Long::sum);
            if (isFollowUpDue(contact, today)) {
                followUpsDue++;
            }
            if (contact.getApplication() != null) {
                linked++;
            }
        }
        return new ContactsSummaryResponse(
                contacts.stream().map(ContactResponse::from).toList(),
                byStatus,
                followUpsDue,
                linked,
                "Referral status and dates are self-reported; "
                        + "nothing is sent to contacts by this app.");
    }

    /** Due = follow-up date today/past and the ask is not settled. */
    static boolean isFollowUpDue(Contact contact, LocalDate today) {
        return contact.getFollowUpDate() != null
                && !contact.getFollowUpDate().isAfter(today)
                && contact.getReferralStatus() != ReferralStatus.DECLINED
                && contact.getReferralStatus() != ReferralStatus.REFERRED;
    }

    @Transactional
    public ContactResponse create(String ownerEmail, ContactRequest request) {
        AppUser owner = requireOwner(ownerEmail);
        Contact contact = new Contact(owner);
        apply(contact, owner, request);
        return ContactResponse.from(contactRepository.save(contact));
    }

    @Transactional
    public ContactResponse update(String ownerEmail, Long contactId, ContactRequest request) {
        AppUser owner = requireOwner(ownerEmail);
        Contact contact = requireContact(owner, contactId);
        apply(contact, owner, request);
        return ContactResponse.from(contactRepository.save(contact));
    }

    /** Quick pipeline move; provided dates stamp contact/follow-up, nulls keep. */
    @Transactional
    public ContactResponse updateReferralStatus(
            String ownerEmail, Long contactId, ReferralStatusUpdateRequest request) {
        AppUser owner = requireOwner(ownerEmail);
        Contact contact = requireContact(owner, contactId);
        contact.setReferralStatus(request.referralStatus());
        if (request.lastContactedDate() != null) {
            contact.setLastContactedDate(request.lastContactedDate());
        }
        if (request.followUpDate() != null) {
            contact.setFollowUpDate(request.followUpDate());
        }
        return ContactResponse.from(contactRepository.save(contact));
    }

    @Transactional
    public void delete(String ownerEmail, Long contactId) {
        AppUser owner = requireOwner(ownerEmail);
        contactRepository.delete(requireContact(owner, contactId));
    }

    private void apply(Contact contact, AppUser owner, ContactRequest request) {
        contact.setName(request.name().trim());
        contact.setCompany(blankToNull(request.company()));
        contact.setTitle(blankToNull(request.title()));
        contact.setEmail(blankToNull(request.email()));
        contact.setLinkedinUrl(blankToNull(request.linkedinUrl()));
        contact.setRelationship(blankToNull(request.relationship()));
        contact.setReferralStatus(request.referralStatus() == null
                ? ReferralStatus.NOT_ASKED
                : request.referralStatus());
        contact.setLastContactedDate(request.lastContactedDate());
        contact.setFollowUpDate(request.followUpDate());
        contact.setNotes(blankToNull(request.notes()));
        contact.setApplication(resolveApplication(owner, request.applicationId()));
    }

    private JobApplication resolveApplication(AppUser owner, Long applicationId) {
        if (applicationId == null) {
            return null;
        }
        return applicationRepository.findByIdAndOwnerId(applicationId, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Job application " + applicationId + " not found"));
    }

    private Contact requireContact(AppUser owner, Long contactId) {
        return contactRepository.findByIdAndOwnerId(contactId, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Contact " + contactId + " not found"));
    }

    private AppUser requireOwner(String ownerEmail) {
        return userRepository.findByEmailIgnoreCase(ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
