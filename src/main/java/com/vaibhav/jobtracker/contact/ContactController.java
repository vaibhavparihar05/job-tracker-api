package com.vaibhav.jobtracker.contact;

import com.vaibhav.jobtracker.contact.dto.ContactRequest;
import com.vaibhav.jobtracker.contact.dto.ContactResponse;
import com.vaibhav.jobtracker.contact.dto.ContactsSummaryResponse;
import com.vaibhav.jobtracker.contact.dto.ReferralStatusUpdateRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Networking contacts / referral tracking, owner-scoped. */
@RestController
@RequestMapping("/api/contacts")
@Tag(name = "Contacts", description = "Networking contacts and referral tracking")
public class ContactController {

    private final ContactService contactService;

    public ContactController(ContactService contactService) {
        this.contactService = contactService;
    }

    @GetMapping
    @Operation(summary = "Contacts with referral-pipeline counts and follow-ups due")
    public ContactsSummaryResponse list(
            @AuthenticationPrincipal UserDetails user,
            @RequestParam(required = false) ReferralStatus status,
            @RequestParam(required = false) String search) {
        return contactService.summary(user.getUsername(), status, search);
    }

    @PostMapping
    @Operation(summary = "Add a contact (optionally linked to one of your applications)")
    public ResponseEntity<ContactResponse> create(
            @AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody ContactRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(contactService.create(user.getUsername(), request));
    }

    @PutMapping("/{contactId}")
    @Operation(summary = "Replace a contact")
    public ContactResponse update(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long contactId,
            @Valid @RequestBody ContactRequest request) {
        return contactService.update(user.getUsername(), contactId, request);
    }

    @PatchMapping("/{contactId}/referral-status")
    @Operation(summary = "Move the referral status, optionally stamping contact dates")
    public ContactResponse updateReferralStatus(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long contactId,
            @Valid @RequestBody ReferralStatusUpdateRequest request) {
        return contactService.updateReferralStatus(user.getUsername(), contactId, request);
    }

    @DeleteMapping("/{contactId}")
    @Operation(summary = "Delete a contact")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long contactId) {
        contactService.delete(user.getUsername(), contactId);
        return ResponseEntity.noContent().build();
    }
}
