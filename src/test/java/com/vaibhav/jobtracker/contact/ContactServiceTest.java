package com.vaibhav.jobtracker.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    @Mock
    private ContactRepository contactRepository;

    @Mock
    private JobApplicationRepository applicationRepository;

    @Mock
    private UserRepository userRepository;

    private ContactService service;
    private AppUser owner;
    private JobApplication application;

    @BeforeEach
    void setUp() {
        service = new ContactService(contactRepository, applicationRepository, userRepository);
        owner = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");
        ReflectionTestUtils.setField(owner, "id", 1L);
        application = new JobApplication(owner);
        ReflectionTestUtils.setField(application, "id", 10L);
        application.setCompany("Acme");
        application.setRole("Java Developer");
        lenient().when(userRepository.findByEmailIgnoreCase("vaibhav@example.com"))
                .thenReturn(Optional.of(owner));
        lenient().when(applicationRepository.findByIdAndOwnerId(10L, 1L))
                .thenReturn(Optional.of(application));
        lenient().when(contactRepository.save(any(Contact.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private Contact contact(String name, ReferralStatus status, LocalDate followUp) {
        Contact contact = new Contact(owner);
        contact.setName(name);
        contact.setCompany("Acme");
        contact.setReferralStatus(status);
        contact.setFollowUpDate(followUp);
        return contact;
    }

    private ContactRequest request(Long applicationId) {
        return new ContactRequest(
                "  Priya Sharma ", "Acme", "Senior Engineer", "priya@example.com",
                "https://linkedin.com/in/priya", "LinkedIn connection",
                ReferralStatus.ASKED, LocalDate.of(2026, 12, 20),
                LocalDate.of(2026, 12, 30), applicationId, "Met via post");
    }

    @Test
    void summaryCountsPipelineFollowUpsDueAndLinked() {
        Contact due = contact("Priya", ReferralStatus.ASKED, LocalDate.now().minusDays(1));
        due.setApplication(application);
        Contact settled = contact("Rahul", ReferralStatus.REFERRED, LocalDate.now().minusDays(5));
        Contact future = contact("Sneha", ReferralStatus.NOT_ASKED, LocalDate.now().plusDays(3));
        when(contactRepository.findByOwnerIdOrderByFollowUpDateAscNameAsc(1L))
                .thenReturn(List.of(settled, due, future));

        ContactsSummaryResponse summary = service.summary("vaibhav@example.com", null, null);

        assertThat(summary.contacts()).hasSize(3);
        assertThat(summary.byReferralStatus()).containsEntry(ReferralStatus.ASKED, 1L)
                .containsEntry(ReferralStatus.REFERRED, 1L)
                .containsEntry(ReferralStatus.DECLINED, 0L);
        // Settled REFERRED does not count as due even though date passed.
        assertThat(summary.followUpsDue()).isEqualTo(1);
        assertThat(summary.linkedToApplication()).isEqualTo(1);
        assertThat(summary.note()).contains("self-reported");
    }

    @Test
    void summaryFiltersByStatusAndSearch() {
        Contact priya = contact("Priya Sharma", ReferralStatus.ASKED, null);
        priya.setTitle("Senior Engineer");
        Contact rahul = contact("Rahul Verma", ReferralStatus.NOT_ASKED, null);
        rahul.setCompany("Globex");
        when(contactRepository.findByOwnerIdOrderByFollowUpDateAscNameAsc(1L))
                .thenReturn(List.of(priya, rahul));

        assertThat(service.summary("vaibhav@example.com", ReferralStatus.ASKED, null)
                .contacts()).extracting(ContactResponse::name).containsExactly("Priya Sharma");
        assertThat(service.summary("vaibhav@example.com", null, "globex")
                .contacts()).extracting(ContactResponse::name).containsExactly("Rahul Verma");
        assertThat(service.summary("vaibhav@example.com", null, "senior")
                .contacts()).hasSize(1);
    }

    @Test
    void createTrimsLinksApplicationAndDefaultsStatus() {
        ContactResponse created = service.create("vaibhav@example.com", request(10L));

        assertThat(created.name()).isEqualTo("Priya Sharma");
        assertThat(created.applicationId()).isEqualTo(10L);
        assertThat(created.applicationCompany()).isEqualTo("Acme");
        assertThat(created.referralStatus()).isEqualTo(ReferralStatus.ASKED);

        ContactRequest noStatus = new ContactRequest(
                "Amit", null, null, null, null, null, null, null, null, null, "  ");
        ContactResponse second = service.create("vaibhav@example.com", noStatus);
        assertThat(second.referralStatus()).isEqualTo(ReferralStatus.NOT_ASKED);
        assertThat(second.applicationId()).isNull();
        assertThat(second.notes()).isNull();
    }

    @Test
    void createWithAnotherUsersApplicationIs404AndSavesNothing() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create("vaibhav@example.com", request(99L)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(contactRepository, never()).save(any());
    }

    @Test
    void updateAndDeleteOfMissingContactAre404() {
        when(contactRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("vaibhav@example.com", 7L, request(null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.delete("vaibhav@example.com", 7L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(contactRepository, never()).delete(any());
    }

    @Test
    void referralStatusMoveStampsProvidedDatesAndKeepsOthers() {
        Contact existing = contact("Priya", ReferralStatus.ASKED, LocalDate.of(2026, 12, 30));
        existing.setLastContactedDate(LocalDate.of(2026, 12, 20));
        when(contactRepository.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.of(existing));

        ContactResponse moved = service.updateReferralStatus(
                "vaibhav@example.com", 5L,
                new ReferralStatusUpdateRequest(
                        ReferralStatus.AGREED, LocalDate.of(2026, 12, 27), null));

        assertThat(moved.referralStatus()).isEqualTo(ReferralStatus.AGREED);
        assertThat(moved.lastContactedDate()).isEqualTo(LocalDate.of(2026, 12, 27));
        assertThat(moved.followUpDate()).isEqualTo(LocalDate.of(2026, 12, 30));
    }

    @Test
    void deleteRemovesOwnedContact() {
        Contact existing = contact("Priya", ReferralStatus.NOT_ASKED, null);
        when(contactRepository.findByIdAndOwnerId(5L, 1L)).thenReturn(Optional.of(existing));

        service.delete("vaibhav@example.com", 5L);

        ArgumentCaptor<Contact> captor = ArgumentCaptor.forClass(Contact.class);
        verify(contactRepository).delete(captor.capture());
        assertThat(captor.getValue()).isSameAs(existing);
    }

    @Test
    void followUpDueRuleExcludesSettledAndFuture() {
        LocalDate today = LocalDate.of(2026, 12, 27);
        assertThat(ContactService.isFollowUpDue(
                contact("A", ReferralStatus.ASKED, today), today)).isTrue();
        assertThat(ContactService.isFollowUpDue(
                contact("B", ReferralStatus.DECLINED, today.minusDays(2)), today)).isFalse();
        assertThat(ContactService.isFollowUpDue(
                contact("C", ReferralStatus.NO_RESPONSE, today.plusDays(1)), today)).isFalse();
        assertThat(ContactService.isFollowUpDue(
                contact("D", ReferralStatus.ASKED, null), today)).isFalse();
    }
}
