package com.vaibhav.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
}
