package com.vaibhav.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class JobApplicationServiceTest {

    @Mock
    private JobApplicationRepository applicationRepository;

    @Mock
    private UserRepository userRepository;

    private JobApplicationService service;
    private AppUser owner;

    @BeforeEach
    void setUp() {
        service = new JobApplicationService(applicationRepository, userRepository);
        owner = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");
        ReflectionTestUtils.setField(owner, "id", 1L);
        when(userRepository.findByEmailIgnoreCase("vaibhav@example.com"))
                .thenReturn(Optional.of(owner));
    }

    private JobApplicationRequest sampleRequest() {
        return new JobApplicationRequest(
                "Acme", "Java Developer", "Pune", "https://example.com/jobs/1",
                ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 27),
                new BigDecimal("400000"), new BigDecimal("600000"), "Referred by a friend");
    }

    @Test
    void createScopesApplicationToAuthenticatedOwner() {
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        JobApplicationResponse response = service.create("vaibhav@example.com", sampleRequest());

        ArgumentCaptor<JobApplication> captor = ArgumentCaptor.forClass(JobApplication.class);
        verify(applicationRepository).save(captor.capture());
        assertThat(captor.getValue().getOwner()).isSameAs(owner);
        assertThat(response.company()).isEqualTo("Acme");
        assertThat(response.status()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void createDefaultsStatusAndAppliedDate() {
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        JobApplicationRequest minimal = new JobApplicationRequest(
                "Acme", "Java Developer", null, null, null, null, null, null, null, null);

        JobApplicationResponse response = service.create("vaibhav@example.com", minimal);

        assertThat(response.status()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(response.appliedDate()).isEqualTo(LocalDate.now());
    }

    @Test
    void getReturns404ForAnotherUsersApplication() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get("vaibhav@example.com", 99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void createRejectsSalaryMaxBelowSalaryMin() {
        JobApplicationRequest invalid = new JobApplicationRequest(
                "Acme", "Java Developer", null, null, null, null, null,
                new BigDecimal("600000"), new BigDecimal("400000"), null);

        assertThatThrownBy(() -> service.create("vaibhav@example.com", invalid))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("salaryMax");
    }

    @Test
    void statsCountsEveryStatusAndFollowUpsDue() {
        when(applicationRepository.countByOwnerId(1L)).thenReturn(5L);
        when(applicationRepository.countByOwnerIdAndStatus(eq(1L), any(ApplicationStatus.class)))
                .thenAnswer(invocation -> invocation.getArgument(1) == ApplicationStatus.APPLIED ? 3L : 0L);
        when(applicationRepository.countFollowUpsDue(eq(1L), any(LocalDate.class), any()))
                .thenReturn(2L);

        StatsResponse stats = service.stats("vaibhav@example.com");

        assertThat(stats.totalApplications()).isEqualTo(5L);
        assertThat(stats.byStatus()).containsEntry(ApplicationStatus.APPLIED, 3L);
        assertThat(stats.byStatus()).containsKeys(ApplicationStatus.values());
        assertThat(stats.followUpsDue()).isEqualTo(2L);
    }

    private JobApplication ownedApplication(long id, ApplicationStatus status) {
        JobApplication application = new JobApplication(owner);
        ReflectionTestUtils.setField(application, "id", id);
        application.setCompany("Acme");
        application.setRole("Java Developer");
        application.setStatus(status);
        application.setAppliedDate(LocalDate.of(2026, 12, 20));
        return application;
    }

    @Test
    void updateReturns404ForAnotherUsersApplicationAndDoesNotSave() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update("vaibhav@example.com", 99L, sampleRequest()))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
        verify(applicationRepository, never()).save(any());
    }

    @Test
    void deleteReturns404ForAnotherUsersApplicationAndDoesNotDelete() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete("vaibhav@example.com", 99L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(applicationRepository, never()).delete(any());
    }

    @Test
    void updateStatusReturns404ForAnotherUsersApplicationAndDoesNotSave() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(
                        "vaibhav@example.com", 99L, ApplicationStatus.INTERVIEW))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(applicationRepository, never()).save(any());
    }

    @Test
    void updateOwnedApplicationTrimsFieldsAndNullsBlanks() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        JobApplicationRequest request = new JobApplicationRequest(
                "  Globex  ", "  Backend Developer  ", "   ", "  ",
                ApplicationStatus.SCREENING, LocalDate.of(2026, 12, 21),
                LocalDate.of(2026, 12, 28), null, null, "  ");

        JobApplicationResponse response = service.update("vaibhav@example.com", 7L, request);

        assertThat(response.company()).isEqualTo("Globex");
        assertThat(response.role()).isEqualTo("Backend Developer");
        assertThat(response.location()).isNull();
        assertThat(response.jobUrl()).isNull();
        assertThat(response.notes()).isNull();
        assertThat(response.status()).isEqualTo(ApplicationStatus.SCREENING);
        assertThat(response.followUpDate()).isEqualTo(LocalDate.of(2026, 12, 28));
    }

    @Test
    void updateStatusMovesOwnedApplicationThroughPipeline() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        JobApplicationResponse response = service.updateStatus(
                "vaibhav@example.com", 7L, ApplicationStatus.INTERVIEW);

        assertThat(response.status()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(existing.getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void deleteOwnedApplicationDeletesExactlyThatApplication() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));

        service.delete("vaibhav@example.com", 7L);

        verify(applicationRepository).delete(existing);
    }

    @Test
    void listTrimsSearchAndMapsPageMetadata() {
        Pageable pageable = PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "appliedDate"));
        List<JobApplication> content = List.of(
                ownedApplication(3L, ApplicationStatus.APPLIED),
                ownedApplication(4L, ApplicationStatus.INTERVIEW));
        when(applicationRepository.searchByOwner(
                        eq(1L), eq(ApplicationStatus.APPLIED), eq("acme"), eq(pageable)))
                .thenReturn(new PageImpl<>(content, pageable, 5L));

        PageResponse<JobApplicationResponse> response = service.list(
                "vaibhav@example.com", ApplicationStatus.APPLIED, "  acme  ", pageable);

        assertThat(response.content()).extracting(JobApplicationResponse::id)
                .containsExactly(3L, 4L);
        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(2);
        assertThat(response.totalElements()).isEqualTo(5L);
        assertThat(response.totalPages()).isEqualTo(3);
        assertThat(response.last()).isFalse();
    }

    @Test
    void listTreatsBlankSearchAsNoSearchFilter() {
        Pageable pageable = PageRequest.of(0, 20);
        when(applicationRepository.searchByOwner(eq(1L), isNull(), isNull(), eq(pageable)))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0L));

        PageResponse<JobApplicationResponse> response =
                service.list("vaibhav@example.com", null, "   ", pageable);

        assertThat(response.content()).isEmpty();
        assertThat(response.totalElements()).isZero();
        assertThat(response.last()).isTrue();
    }

    @Test
    void statsAggregatesDistinctStatusCounts() {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        counts.put(ApplicationStatus.APPLIED, 4L);
        counts.put(ApplicationStatus.SCREENING, 3L);
        counts.put(ApplicationStatus.INTERVIEW, 2L);
        counts.put(ApplicationStatus.OFFER, 1L);
        counts.put(ApplicationStatus.REJECTED, 5L);
        counts.put(ApplicationStatus.WITHDRAWN, 1L);
        when(applicationRepository.countByOwnerId(1L)).thenReturn(16L);
        when(applicationRepository.countByOwnerIdAndStatus(eq(1L), any(ApplicationStatus.class)))
                .thenAnswer(invocation -> counts.get(invocation.getArgument(1)));
        when(applicationRepository.countFollowUpsDue(eq(1L), any(LocalDate.class), any()))
                .thenReturn(6L);

        StatsResponse stats = service.stats("vaibhav@example.com");

        assertThat(stats.byStatus()).containsExactlyInAnyOrderEntriesOf(counts);
        assertThat(stats.byStatus().values().stream().mapToLong(Long::longValue).sum())
                .isEqualTo(stats.totalApplications());
        assertThat(stats.followUpsDue()).isEqualTo(6L);
    }

    @Test
    void statsFollowUpsDueUsesTodayAndExcludesClosedStatuses() {
        when(applicationRepository.countByOwnerId(1L)).thenReturn(0L);
        when(applicationRepository.countByOwnerIdAndStatus(eq(1L), any(ApplicationStatus.class)))
                .thenReturn(0L);
        when(applicationRepository.countFollowUpsDue(eq(1L), any(LocalDate.class), any()))
                .thenReturn(0L);

        service.stats("vaibhav@example.com");

        ArgumentCaptor<LocalDate> dateCaptor = ArgumentCaptor.forClass(LocalDate.class);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Collection<ApplicationStatus>> closedCaptor =
                ArgumentCaptor.forClass(Collection.class);
        verify(applicationRepository).countFollowUpsDue(
                eq(1L), dateCaptor.capture(), closedCaptor.capture());
        assertThat(dateCaptor.getValue()).isEqualTo(LocalDate.now());
        assertThat(closedCaptor.getValue()).containsExactlyInAnyOrder(
                ApplicationStatus.OFFER,
                ApplicationStatus.REJECTED,
                ApplicationStatus.WITHDRAWN);
    }
}
