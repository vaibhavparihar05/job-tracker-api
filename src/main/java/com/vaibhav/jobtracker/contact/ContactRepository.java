package com.vaibhav.jobtracker.contact;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContactRepository extends JpaRepository<Contact, Long> {

    /** Owner's contacts, follow-ups first (dated before undated), then name. */
    List<Contact> findByOwnerIdOrderByFollowUpDateAscNameAsc(Long ownerId);

    /** Scoped lookup so another user's contact id looks missing (404). */
    Optional<Contact> findByIdAndOwnerId(Long id, Long ownerId);
}
