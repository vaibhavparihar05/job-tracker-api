package com.vaibhav.jobtracker.application;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vaibhav.jobtracker.application.dto.AnalyticsResponse;
import com.vaibhav.jobtracker.application.dto.ImportReport;
import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.RemindersResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.application.dto.StatusHistoryResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.config.SecurityConfig;
import com.vaibhav.jobtracker.security.AppUserDetailsService;
import com.vaibhav.jobtracker.security.JwtService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(JobApplicationController.class)
@Import(SecurityConfig.class)
class JobApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private JobApplicationService applicationService;

    // Dependencies of the JWT filter component picked up by the web slice.
    @MockBean
    private JwtService jwtService;

    @MockBean
    private AppUserDetailsService userDetailsService;

    @Test
    void unauthenticatedRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void createReturns201WithCreatedApplication() throws Exception {
        JobApplicationResponse created = new JobApplicationResponse(
                1L, "Acme", "Java Developer", "Pune", null,
                ApplicationStatus.APPLIED, LocalDate.of(2026, 12, 20), null,
                null, null, null, Instant.now(), Instant.now());
        when(applicationService.create(eq("vaibhav@example.com"), any(JobApplicationRequest.class)))
                .thenReturn(created);

        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company": "Acme", "role": "Java Developer", "location": "Pune"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.company").value("Acme"))
                .andExpect(jsonPath("$.status").value("APPLIED"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void createWithBlankCompanyReturns400WithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/applications")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"company": "", "role": ""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.company").exists())
                .andExpect(jsonPath("$.fieldErrors.role").exists());
    }

    private JobApplicationResponse sampleResponse(ApplicationStatus status) {
        return new JobApplicationResponse(
                1L, "Acme", "Java Developer", "Pune", null,
                status, LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 27),
                null, null, null, Instant.now(), Instant.now());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void statsReturnsAggregatedCounts() throws Exception {
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            byStatus.put(status, 0L);
        }
        byStatus.put(ApplicationStatus.APPLIED, 4L);
        byStatus.put(ApplicationStatus.INTERVIEW, 2L);
        when(applicationService.stats("vaibhav@example.com"))
                .thenReturn(new StatsResponse(6L, byStatus, 3L));

        mockMvc.perform(get("/api/applications/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").value(6))
                .andExpect(jsonPath("$.byStatus.APPLIED").value(4))
                .andExpect(jsonPath("$.byStatus.INTERVIEW").value(2))
                .andExpect(jsonPath("$.byStatus.OFFER").value(0))
                .andExpect(jsonPath("$.followUpsDue").value(3));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void listUsesDefaultPaginationAndSort() throws Exception {
        when(applicationService.list(
                        eq("vaibhav@example.com"), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(), 0, 20, 0L, 0, true));

        mockMvc.perform(get("/api/applications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(applicationService).list(
                eq("vaibhav@example.com"), isNull(), isNull(), captor.capture());
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(20);
        assertThat(captor.getValue().getSort())
                .containsExactly(Sort.Order.desc("appliedDate"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void listPassesStatusSearchAndExplicitSort() throws Exception {
        when(applicationService.list(
                        eq("vaibhav@example.com"),
                        eq(ApplicationStatus.INTERVIEW),
                        eq("acme"),
                        any(Pageable.class)))
                .thenReturn(new PageResponse<>(
                        List.of(sampleResponse(ApplicationStatus.INTERVIEW)),
                        1, 5, 6L, 2, false));

        mockMvc.perform(get("/api/applications")
                        .param("status", "INTERVIEW")
                        .param("search", "acme")
                        .param("page", "1")
                        .param("size", "5")
                        .param("sort", "company,asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].company").value("Acme"))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.last").value(false));

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(applicationService).list(
                eq("vaibhav@example.com"),
                eq(ApplicationStatus.INTERVIEW),
                eq("acme"),
                captor.capture());
        assertThat(captor.getValue().getPageNumber()).isEqualTo(1);
        assertThat(captor.getValue().getPageSize()).isEqualTo(5);
        assertThat(captor.getValue().getSort()).containsExactly(Sort.Order.asc("company"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void listWithInvalidStatusReturns400() throws Exception {
        mockMvc.perform(get("/api/applications").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void updateStatusReturnsUpdatedApplication() throws Exception {
        when(applicationService.updateStatus(
                        "vaibhav@example.com", 1L, ApplicationStatus.INTERVIEW))
                .thenReturn(sampleResponse(ApplicationStatus.INTERVIEW));

        mockMvc.perform(patch("/api/applications/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "INTERVIEW"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void updateStatusWithMissingStatusReturns400WithFieldError() throws Exception {
        mockMvc.perform(patch("/api/applications/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.status").exists());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void updateStatusWithInvalidStatusReturns400() throws Exception {
        mockMvc.perform(patch("/api/applications/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "HIRED"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void getAnotherUsersApplicationReturns404() throws Exception {
        when(applicationService.get("vaibhav@example.com", 99L))
                .thenThrow(new ResourceNotFoundException("Job application 99 not found"));

        mockMvc.perform(get("/api/applications/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Job application 99 not found"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void deleteReturns204() throws Exception {
        mockMvc.perform(delete("/api/applications/1"))
                .andExpect(status().isNoContent());

        verify(applicationService).delete("vaibhav@example.com", 1L);
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void exportCsvDownloadsAttachment() throws Exception {
        when(applicationService.exportCsv("vaibhav@example.com"))
                .thenReturn("company,role\r\nAcme,Java Developer\r\n");

        mockMvc.perform(get("/api/applications/export.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"job-applications.csv\""))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string("company,role\r\nAcme,Java Developer\r\n"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void importCsvPassesDryRunAndReturnsReport() throws Exception {
        when(applicationService.importCsv(eq("vaibhav@example.com"), any(String.class), eq(true)))
                .thenReturn(new ImportReport(true, 2, 1, 1,
                        List.of(new ImportReport.RowError(3, "company is required"))));
        MockMultipartFile file = new MockMultipartFile(
                "file", "apps.csv", "text/csv",
                "company,role\nAcme,Dev\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/applications/import").file(file).param("dryRun", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dryRun").value(true))
                .andExpect(jsonPath("$.imported").value(1))
                .andExpect(jsonPath("$.skippedDuplicates").value(1))
                .andExpect(jsonPath("$.errors[0].row").value(3));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void importCsvEmptyFileReturns400() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "apps.csv", "text/csv", new byte[0]);

        mockMvc.perform(multipart("/api/applications/import").file(file))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("CSV file is empty"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void analyticsReturnsFunnelAndNote() throws Exception {
        when(applicationService.analytics("vaibhav@example.com")).thenReturn(
                new AnalyticsResponse(
                        Instant.parse("2026-12-27T10:00:00Z"), 5,
                        new AnalyticsResponse.Funnel(5, 3, 2, 1, 0.6, 2.0 / 3.0, 0.5, 0.2),
                        List.of(new AnalyticsResponse.WeekBucket(LocalDate.of(2026, 12, 21), 4)),
                        List.of(new AnalyticsResponse.LocationCount("Pune", 3)),
                        new AnalyticsResponse.SalaryStats(
                                3, new BigDecimal("400000"), 3, new BigDecimal("700000"),
                                new BigDecimal("300000"), new BigDecimal("900000")),
                        1,
                        List.of(new AnalyticsResponse.StaleApplication(
                                1L, "Acme", "Java Developer", ApplicationStatus.APPLIED,
                                Instant.parse("2026-12-01T10:00:00Z"), 26)),
                        "Funnel uses recorded status history"));

        mockMvc.perform(get("/api/applications/analytics"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalApplications").value(5))
                .andExpect(jsonPath("$.funnel.screening").value(3))
                .andExpect(jsonPath("$.funnel.appliedToOfferRate").value(0.2))
                .andExpect(jsonPath("$.applicationsPerWeek[0].count").value(4))
                .andExpect(jsonPath("$.topLocations[0].location").value("Pune"))
                .andExpect(jsonPath("$.salary.medianSalaryMin").value(400000))
                .andExpect(jsonPath("$.staleCount").value(1))
                .andExpect(jsonPath("$.note").value("Funnel uses recorded status history"));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void historyReturnsTransitionsOldestFirst() throws Exception {
        when(applicationService.history("vaibhav@example.com", 7L)).thenReturn(List.of(
                new StatusHistoryResponse(1L, 7L, null, ApplicationStatus.APPLIED,
                        Instant.parse("2026-12-20T10:00:00Z")),
                new StatusHistoryResponse(2L, 7L, ApplicationStatus.APPLIED,
                        ApplicationStatus.INTERVIEW, Instant.parse("2026-12-24T10:00:00Z"))));

        mockMvc.perform(get("/api/applications/7/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].fromStatus").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].toStatus").value("APPLIED"))
                .andExpect(jsonPath("$[1].fromStatus").value("APPLIED"))
                .andExpect(jsonPath("$[1].toStatus").value("INTERVIEW"))
                .andExpect(jsonPath("$[1].applicationId").value(7));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void historyForMissingApplicationReturns404() throws Exception {
        when(applicationService.history("vaibhav@example.com", 99L))
                .thenThrow(new ResourceNotFoundException("Job application 99 not found"));

        mockMvc.perform(get("/api/applications/99/history"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void remindersReturnsDigestGroupsAndActions() throws Exception {
        when(applicationService.reminders("vaibhav@example.com")).thenReturn(
                new RemindersResponse(
                        Instant.parse("2026-12-27T10:00:00Z"), LocalDate.of(2026, 12, 27),
                        1,
                        List.of(new RemindersResponse.ReminderItem(
                                1L, "Acme", "Java Developer", ApplicationStatus.APPLIED,
                                LocalDate.of(2026, 12, 24), -3L,
                                "Follow up today \u2014 3 days overdue.")),
                        0, List.of(),
                        1,
                        List.of(new RemindersResponse.ReminderItem(
                                2L, "Globex", "Backend Developer", ApplicationStatus.SCREENING,
                                LocalDate.of(2027, 1, 2), 6L,
                                "Follow-up due in 6 days.")),
                        1,
                        List.of(new RemindersResponse.StaleItem(
                                3L, "Initech", "Java Developer", ApplicationStatus.APPLIED,
                                Instant.parse("2026-12-01T10:00:00Z"), 26,
                                "No update in 26 days.")),
                        1,
                        List.of(new RemindersResponse.ReminderItem(
                                4L, "Umbrella", "Java Developer", ApplicationStatus.INTERVIEW,
                                null, null, "Interview stage \u2014 confirm the schedule.")),
                        List.of("Send 1 overdue follow-up today, oldest first."),
                        "Rule-based digest; nothing is emailed or sent."));

        mockMvc.perform(get("/api/applications/reminders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.today").value("2026-12-27"))
                .andExpect(jsonPath("$.overdueCount").value(1))
                .andExpect(jsonPath("$.overdue[0].company").value("Acme"))
                .andExpect(jsonPath("$.overdue[0].daysUntilFollowUp").value(-3))
                .andExpect(jsonPath("$.dueTodayCount").value(0))
                .andExpect(jsonPath("$.dueNext7Days[0].daysUntilFollowUp").value(6))
                .andExpect(jsonPath("$.staleCount").value(1))
                .andExpect(jsonPath("$.stale[0].daysSinceUpdate").value(26))
                .andExpect(jsonPath("$.interviewStageCount").value(1))
                .andExpect(jsonPath("$.interviewStage[0].status").value("INTERVIEW"))
                .andExpect(jsonPath("$.suggestedActions[0]")
                        .value("Send 1 overdue follow-up today, oldest first."))
                .andExpect(jsonPath("$.note").value(
                        "Rule-based digest; nothing is emailed or sent."));
    }
}
