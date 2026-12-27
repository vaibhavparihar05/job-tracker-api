package com.vaibhav.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vaibhav.jobtracker.application.dto.AnalyticsResponse;
import com.vaibhav.jobtracker.application.dto.ImportReport;
import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.RemindersResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.application.dto.StatusHistoryResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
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
    private ApplicationStatusHistoryRepository historyRepository;

    @Mock
    private UserRepository userRepository;

    private JobApplicationService service;
    private AppUser owner;

    @BeforeEach
    void setUp() {
        service = new JobApplicationService(applicationRepository, historyRepository, userRepository);
        owner = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");
        ReflectionTestUtils.setField(owner, "id", 1L);
        // Lenient: the static computeAnalytics/computeReminders tests never
        // resolve the owner, so strict stubbing would flag this as unused.
        lenient().when(userRepository.findByEmailIgnoreCase("vaibhav@example.com"))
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

    @Test
    void exportCsvQuotesFieldsAndScopesToOwner() {
        JobApplication app = ownedApplication(7L, ApplicationStatus.INTERVIEW);
        app.setCompany("Acme, Inc.");
        app.setNotes("Said \"yes\"\nSecond line");
        app.setSalaryMin(new BigDecimal("400000"));
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of(app));

        String csv = service.exportCsv("vaibhav@example.com");

        assertThat(csv).startsWith(
                "company,role,location,jobUrl,status,appliedDate,followUpDate,salaryMin,salaryMax,notes\r\n");
        assertThat(csv).contains("\"Acme, Inc.\",Java Developer,,,INTERVIEW,2026-12-20,,400000,,");
        assertThat(csv).contains("\"Said \"\"yes\"\"\nSecond line\"");
    }

    @Test
    void importCsvImportsValidRowsAndReportsErrorsAndDuplicates() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of(existing));
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        String csv = """
                company,role,status,appliedDate,salaryMin,salaryMax,notes
                Globex,Backend Developer,interview,2026-12-21,500000,700000,"Remote, Pune team"
                Acme,Java Developer,APPLIED,2026-12-20,,,
                Globex,Backend Developer,APPLIED,2026-12-21,,,
                ,Missing Company,APPLIED,2026-12-21,,,
                Initech,QA,HIRED,2026-12-21,,,
                Umbrella,DevOps,APPLIED,21-12-2026,,,
                """;

        ImportReport report = service.importCsv("vaibhav@example.com", csv, false);

        assertThat(report.dryRun()).isFalse();
        assertThat(report.totalRows()).isEqualTo(6);
        assertThat(report.imported()).isEqualTo(1);
        assertThat(report.skippedDuplicates()).isEqualTo(2);
        assertThat(report.errors()).extracting(ImportReport.RowError::row)
                .containsExactly(5, 6, 7);
        ArgumentCaptor<JobApplication> captor = ArgumentCaptor.forClass(JobApplication.class);
        verify(applicationRepository).save(captor.capture());
        assertThat(captor.getValue().getCompany()).isEqualTo("Globex");
        assertThat(captor.getValue().getStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(captor.getValue().getNotes()).isEqualTo("Remote, Pune team");
        assertThat(captor.getValue().getOwner()).isSameAs(owner);
    }

    @Test
    void importCsvDryRunSavesNothing() {
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of());
        String csv = "company,role\nGlobex,Backend Developer\n";

        ImportReport report = service.importCsv("vaibhav@example.com", csv, true);

        assertThat(report.dryRun()).isTrue();
        assertThat(report.imported()).isEqualTo(1);
        verify(applicationRepository, never()).save(any());
    }

    @Test
    void importCsvRejectsMissingHeaderAndEmptyFile() {
        assertThatThrownBy(() -> service.importCsv(
                        "vaibhav@example.com", "name,title\nAcme,Dev\n", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("company and role");
        assertThatThrownBy(() -> service.importCsv("vaibhav@example.com", "  ", false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("empty");
    }

    @Test
    void exportThenImportRoundTrips() {
        JobApplication app = ownedApplication(7L, ApplicationStatus.APPLIED);
        app.setNotes("=SUM(A1:A2) is not a formula here");
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of(app), List.of());
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        String csv = service.exportCsv("vaibhav@example.com");
        ImportReport report = service.importCsv("vaibhav@example.com", csv, false);

        assertThat(report.imported()).isEqualTo(1);
        assertThat(report.errors()).isEmpty();
        ArgumentCaptor<JobApplication> captor = ArgumentCaptor.forClass(JobApplication.class);
        verify(applicationRepository).save(captor.capture());
        assertThat(captor.getValue().getNotes()).isEqualTo("=SUM(A1:A2) is not a formula here");
    }

    private JobApplication analyticsApp(
            long id, ApplicationStatus status, LocalDate applied, String location,
            String salaryMin, String salaryMax, Instant updatedAt) {
        JobApplication app = ownedApplication(id, status);
        app.setAppliedDate(applied);
        app.setLocation(location);
        app.setSalaryMin(salaryMin == null ? null : new BigDecimal(salaryMin));
        app.setSalaryMax(salaryMax == null ? null : new BigDecimal(salaryMax));
        ReflectionTestUtils.setField(app, "updatedAt", updatedAt);
        return app;
    }

    @Test
    void analyticsFunnelIsReachedStageSnapshotWithHonestNote() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        List<JobApplication> apps = List.of(
                analyticsApp(1, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 21), "Pune", null, null, now),
                analyticsApp(2, ApplicationStatus.SCREENING, LocalDate.of(2026, 12, 21), "Pune", null, null, now),
                analyticsApp(3, ApplicationStatus.INTERVIEW, LocalDate.of(2026, 12, 22), "Remote", null, null, now),
                analyticsApp(4, ApplicationStatus.OFFER, LocalDate.of(2026, 12, 23), "Remote", null, null, now),
                analyticsApp(5, ApplicationStatus.REJECTED, LocalDate.of(2026, 12, 23), null, null, null, now));

        AnalyticsResponse result =
                JobApplicationService.computeAnalytics(apps, LocalDate.of(2026, 12, 27), now);

        assertThat(result.totalApplications()).isEqualTo(5);
        assertThat(result.funnel().applied()).isEqualTo(5);
        assertThat(result.funnel().screening()).isEqualTo(3);
        assertThat(result.funnel().interview()).isEqualTo(2);
        assertThat(result.funnel().offer()).isEqualTo(1);
        assertThat(result.funnel().appliedToScreeningRate()).isEqualTo(0.6);
        assertThat(result.funnel().screeningToInterviewRate())
                .isCloseTo(2.0 / 3.0, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(result.funnel().interviewToOfferRate()).isEqualTo(0.5);
        assertThat(result.funnel().appliedToOfferRate()).isEqualTo(0.2);
        assertThat(result.note()).contains("recorded status history");
    }

    @Test
    void analyticsWeeklyBucketsZeroFilledAndLocationsGrouped() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        // 2026-12-27 is a Sunday; its ISO week starts Monday 2026-12-21.
        List<JobApplication> apps = List.of(
                analyticsApp(1, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 21), "Pune", null, null, now),
                analyticsApp(2, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 27), " pune ", null, null, now),
                analyticsApp(3, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 14), "Remote", null, null, now),
                analyticsApp(4, ApplicationStatus.APPLIED, LocalDate.of(2026, 9, 1), "Oldtown", null, null, now));

        AnalyticsResponse result =
                JobApplicationService.computeAnalytics(apps, LocalDate.of(2026, 12, 27), now);

        assertThat(result.applicationsPerWeek()).hasSize(8);
        assertThat(result.applicationsPerWeek().get(7).weekStart())
                .isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(result.applicationsPerWeek().get(7).count()).isEqualTo(2);
        assertThat(result.applicationsPerWeek().get(6).count()).isEqualTo(1);
        assertThat(result.applicationsPerWeek().get(0).count()).isZero();
        assertThat(result.topLocations()).hasSize(3);
        assertThat(result.topLocations().get(0).location()).isEqualTo("Pune");
        assertThat(result.topLocations().get(0).count()).isEqualTo(2);
    }

    @Test
    void analyticsSalaryMediansAndStaleActiveOnly() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        List<JobApplication> apps = List.of(
                analyticsApp(1, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 1), "Pune",
                        "300000", "500000", now.minus(Duration.ofDays(20))),
                analyticsApp(2, ApplicationStatus.INTERVIEW, LocalDate.of(2026, 12, 2), "Pune",
                        "400000", "700000", now.minus(Duration.ofDays(14))),
                analyticsApp(3, ApplicationStatus.SCREENING, LocalDate.of(2026, 12, 3), "Pune",
                        "500000", null, now.minus(Duration.ofDays(13))),
                analyticsApp(4, ApplicationStatus.REJECTED, LocalDate.of(2026, 11, 1), "Pune",
                        null, "900000", now.minus(Duration.ofDays(60))));

        AnalyticsResponse result =
                JobApplicationService.computeAnalytics(apps, LocalDate.of(2026, 12, 27), now);

        assertThat(result.salary().withSalaryMin()).isEqualTo(3);
        assertThat(result.salary().medianSalaryMin()).isEqualByComparingTo("400000");
        assertThat(result.salary().withSalaryMax()).isEqualTo(3);
        assertThat(result.salary().medianSalaryMax()).isEqualByComparingTo("700000");
        assertThat(result.salary().lowestSalaryMin()).isEqualByComparingTo("300000");
        assertThat(result.salary().highestSalaryMax()).isEqualByComparingTo("900000");
        // 20d and exactly-14d active are stale; 13d is not; rejected never is.
        assertThat(result.staleCount()).isEqualTo(2);
        assertThat(result.staleApplications()).extracting(
                AnalyticsResponse.StaleApplication::id).containsExactly(1L, 2L);
        assertThat(result.staleApplications().get(0).daysSinceUpdate()).isEqualTo(20);
    }

    @Test
    void analyticsEmptyIsZeroesAndNullRates() {
        AnalyticsResponse result = JobApplicationService.computeAnalytics(
                List.of(), LocalDate.of(2026, 12, 27), Instant.parse("2026-12-27T10:00:00Z"));

        assertThat(result.totalApplications()).isZero();
        assertThat(result.funnel().appliedToScreeningRate()).isNull();
        assertThat(result.applicationsPerWeek()).hasSize(8);
        assertThat(result.topLocations()).isEmpty();
        assertThat(result.salary().medianSalaryMin()).isNull();
        assertThat(result.staleCount()).isZero();
    }

    @Test
    void analyticsScopesToOwner() {
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of(ownedApplication(1L, ApplicationStatus.APPLIED)));
        when(historyRepository.findByOwnerId(1L)).thenReturn(List.of());

        AnalyticsResponse result = service.analytics("vaibhav@example.com");

        assertThat(result.totalApplications()).isEqualTo(1);
        verify(applicationRepository).findByOwnerIdOrderByAppliedDateDescIdDesc(1L);
        verify(historyRepository).findByOwnerId(1L);
    }

    private ApplicationStatusHistory historyEntry(
            JobApplication app, ApplicationStatus from, ApplicationStatus to, Instant at) {
        ApplicationStatusHistory entry = new ApplicationStatusHistory(app, from, to);
        ReflectionTestUtils.setField(entry, "changedAt", at);
        return entry;
    }

    @Test
    void createRecordsCreationHistoryEntry() {
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.create("vaibhav@example.com", sampleRequest());

        ArgumentCaptor<ApplicationStatusHistory> captor =
                ArgumentCaptor.forClass(ApplicationStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isNull();
        assertThat(captor.getValue().getToStatus()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void updateStatusRecordsTransitionButNotNoOpMove() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.updateStatus("vaibhav@example.com", 7L, ApplicationStatus.SCREENING);
        service.updateStatus("vaibhav@example.com", 7L, ApplicationStatus.SCREENING);

        ArgumentCaptor<ApplicationStatusHistory> captor =
                ArgumentCaptor.forClass(ApplicationStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(captor.getValue().getToStatus()).isEqualTo(ApplicationStatus.SCREENING);
        assertThat(captor.getValue().getApplication()).isSameAs(existing);
    }

    @Test
    void updateRecordsHistoryOnlyWhenStatusChanges() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.APPLIED);
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));
        when(applicationRepository.save(any(JobApplication.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.update("vaibhav@example.com", 7L, sampleRequest());
        verify(historyRepository, never()).save(any());

        JobApplicationRequest moved = new JobApplicationRequest(
                "Acme", "Java Developer", "Pune", null,
                ApplicationStatus.INTERVIEW, LocalDate.of(2026, 12, 20), null, null, null, null);
        service.update("vaibhav@example.com", 7L, moved);

        ArgumentCaptor<ApplicationStatusHistory> captor =
                ArgumentCaptor.forClass(ApplicationStatusHistory.class);
        verify(historyRepository).save(captor.capture());
        assertThat(captor.getValue().getFromStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(captor.getValue().getToStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void historyReturnsOwnedTransitionsOldestFirst() {
        JobApplication existing = ownedApplication(7L, ApplicationStatus.INTERVIEW);
        Instant created = Instant.parse("2026-12-20T10:00:00Z");
        Instant moved = Instant.parse("2026-12-24T10:00:00Z");
        when(applicationRepository.findByIdAndOwnerId(7L, 1L)).thenReturn(Optional.of(existing));
        when(historyRepository.findByApplicationIdOrderByChangedAtAscIdAsc(7L)).thenReturn(List.of(
                historyEntry(existing, null, ApplicationStatus.APPLIED, created),
                historyEntry(existing, ApplicationStatus.APPLIED, ApplicationStatus.INTERVIEW, moved)));

        List<StatusHistoryResponse> history = service.history("vaibhav@example.com", 7L);

        assertThat(history).hasSize(2);
        assertThat(history.get(0).fromStatus()).isNull();
        assertThat(history.get(0).toStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(history.get(0).changedAt()).isEqualTo(created);
        assertThat(history.get(1).fromStatus()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(history.get(1).toStatus()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(history.get(1).applicationId()).isEqualTo(7L);
    }

    @Test
    void historyReturns404ForAnotherUsersApplication() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.history("vaibhav@example.com", 99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
        verify(historyRepository, never()).findByApplicationIdOrderByChangedAtAscIdAsc(any());
    }

    @Test
    void analyticsFunnelCreditsStagesPassedBeforeRejection() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        JobApplication rejectedAfterInterview =
                analyticsApp(1, ApplicationStatus.REJECTED, LocalDate.of(2026, 12, 21), "Pune", null, null, now);
        JobApplication stillApplied =
                analyticsApp(2, ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 22), "Pune", null, null, now);
        List<ApplicationStatusHistory> history = List.of(
                historyEntry(rejectedAfterInterview, null, ApplicationStatus.APPLIED, now),
                historyEntry(rejectedAfterInterview,
                        ApplicationStatus.APPLIED, ApplicationStatus.SCREENING, now),
                historyEntry(rejectedAfterInterview,
                        ApplicationStatus.SCREENING, ApplicationStatus.INTERVIEW, now),
                historyEntry(rejectedAfterInterview,
                        ApplicationStatus.INTERVIEW, ApplicationStatus.REJECTED, now),
                historyEntry(stillApplied, null, ApplicationStatus.APPLIED, now));

        AnalyticsResponse result = JobApplicationService.computeAnalytics(
                List.of(rejectedAfterInterview, stillApplied),
                history, LocalDate.of(2026, 12, 27), now);

        assertThat(result.funnel().applied()).isEqualTo(2);
        assertThat(result.funnel().screening()).isEqualTo(1);
        assertThat(result.funnel().interview()).isEqualTo(1);
        assertThat(result.funnel().offer()).isZero();
        assertThat(result.funnel().appliedToScreeningRate()).isEqualTo(0.5);
        assertThat(result.note()).contains("backfilled");
    }

    private JobApplication reminderApp(
            long id, ApplicationStatus status, LocalDate followUp, Instant updatedAt) {
        JobApplication app = ownedApplication(id, status);
        app.setFollowUpDate(followUp);
        ReflectionTestUtils.setField(app, "updatedAt", updatedAt);
        return app;
    }

    @Test
    void remindersGroupFollowUpsByDueWindowAndExcludeClosed() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        LocalDate today = LocalDate.of(2026, 12, 27);
        List<JobApplication> apps = List.of(
                reminderApp(1, ApplicationStatus.APPLIED, today.minusDays(3), now),
                reminderApp(2, ApplicationStatus.SCREENING, today.minusDays(1), now),
                reminderApp(3, ApplicationStatus.APPLIED, today, now),
                reminderApp(4, ApplicationStatus.APPLIED, today.plusDays(7), now),
                reminderApp(5, ApplicationStatus.APPLIED, today.plusDays(8), now),
                reminderApp(6, ApplicationStatus.REJECTED, today.minusDays(5), now),
                reminderApp(7, ApplicationStatus.OFFER, today, now),
                reminderApp(8, ApplicationStatus.APPLIED, null, now));

        RemindersResponse result = JobApplicationService.computeReminders(apps, today, now);

        assertThat(result.today()).isEqualTo(today);
        // Oldest overdue first; rejected/offer never appear; +8d is outside the window.
        assertThat(result.overdue()).extracting(RemindersResponse.ReminderItem::id)
                .containsExactly(1L, 2L);
        assertThat(result.overdueCount()).isEqualTo(2);
        assertThat(result.overdue().get(0).daysUntilFollowUp()).isEqualTo(-3L);
        assertThat(result.overdue().get(0).suggestedAction()).contains("3 days overdue");
        assertThat(result.dueToday()).extracting(RemindersResponse.ReminderItem::id)
                .containsExactly(3L);
        assertThat(result.dueToday().get(0).daysUntilFollowUp()).isZero();
        assertThat(result.dueNext7Days()).extracting(RemindersResponse.ReminderItem::id)
                .containsExactly(4L);
        assertThat(result.dueNext7Days().get(0).suggestedAction()).contains("due in 7 days");
        assertThat(result.suggestedActions().get(0)).contains("2 overdue follow-ups");
        assertThat(result.note()).contains("nothing is emailed");
    }

    @Test
    void remindersStaleAndInterviewStageWithHonestNote() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        LocalDate today = LocalDate.of(2026, 12, 27);
        List<JobApplication> apps = List.of(
                reminderApp(1, ApplicationStatus.APPLIED, null, now.minus(Duration.ofDays(20))),
                reminderApp(2, ApplicationStatus.INTERVIEW, today.plusDays(2),
                        now.minus(Duration.ofDays(14))),
                reminderApp(3, ApplicationStatus.INTERVIEW, null, now),
                reminderApp(4, ApplicationStatus.REJECTED, null, now.minus(Duration.ofDays(60))),
                reminderApp(5, ApplicationStatus.SCREENING, null, now.minus(Duration.ofDays(13))));

        RemindersResponse result = JobApplicationService.computeReminders(apps, today, now);

        // 20d and exactly-14d active are stale; 13d is not; rejected never is.
        assertThat(result.staleCount()).isEqualTo(2);
        assertThat(result.stale()).extracting(RemindersResponse.StaleItem::id)
                .containsExactly(1L, 2L);
        assertThat(result.stale().get(0).daysSinceUpdate()).isEqualTo(20);
        assertThat(result.stale().get(0).suggestedAction()).contains("No update in 20 days");
        // Interview list: dated first, undated last, null daysUntil when no date.
        assertThat(result.interviewStageCount()).isEqualTo(2);
        assertThat(result.interviewStage()).extracting(RemindersResponse.ReminderItem::id)
                .containsExactly(2L, 3L);
        assertThat(result.interviewStage().get(1).daysUntilFollowUp()).isNull();
        assertThat(result.interviewStage().get(0).suggestedAction())
                .contains("Interview stage");
        assertThat(result.note()).contains("no interview-date field");
        assertThat(result.suggestedActions())
                .anyMatch(action -> action.contains("interview-stage"));
    }

    @Test
    void remindersEmptyIsAllClear() {
        RemindersResponse result = JobApplicationService.computeReminders(
                List.of(), LocalDate.of(2026, 12, 27), Instant.parse("2026-12-27T10:00:00Z"));

        assertThat(result.overdueCount()).isZero();
        assertThat(result.dueTodayCount()).isZero();
        assertThat(result.dueNext7DaysCount()).isZero();
        assertThat(result.staleCount()).isZero();
        assertThat(result.interviewStageCount()).isZero();
        assertThat(result.suggestedActions()).hasSize(1);
        assertThat(result.suggestedActions().get(0)).contains("Nothing needs attention");
    }

    @Test
    void remindersCapListsButCountsStayExact() {
        Instant now = Instant.parse("2026-12-27T10:00:00Z");
        LocalDate today = LocalDate.of(2026, 12, 27);
        List<JobApplication> apps = new java.util.ArrayList<>();
        for (long id = 1; id <= 25; id++) {
            apps.add(reminderApp(id, ApplicationStatus.APPLIED, today.minusDays(1), now));
        }

        RemindersResponse result = JobApplicationService.computeReminders(apps, today, now);

        assertThat(result.overdueCount()).isEqualTo(25);
        assertThat(result.overdue()).hasSize(20);
    }

    @Test
    void remindersScopesToOwner() {
        when(applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(1L))
                .thenReturn(List.of(ownedApplication(1L, ApplicationStatus.APPLIED)));

        RemindersResponse result = service.reminders("vaibhav@example.com");

        assertThat(result.today()).isEqualTo(LocalDate.now());
        verify(applicationRepository).findByOwnerIdOrderByAppliedDateDescIdDesc(1L);
    }
}
