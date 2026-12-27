package com.vaibhav.jobtracker.application;

import com.vaibhav.jobtracker.application.dto.AnalyticsResponse;
import com.vaibhav.jobtracker.application.dto.ImportReport;
import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.RemindersResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.application.dto.StatusHistoryResponse;
import com.vaibhav.jobtracker.application.dto.StatusUpdateRequest;
import com.vaibhav.jobtracker.common.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.nio.charset.StandardCharsets;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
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
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/applications")
@Tag(name = "Job applications", description = "CRUD, search and stats for your own applications")
public class JobApplicationController {

    private final JobApplicationService applicationService;

    public JobApplicationController(JobApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping
    @Operation(summary = "Create a job application")
    public ResponseEntity<JobApplicationResponse> create(
            @AuthenticationPrincipal UserDetails user,
            @Valid @RequestBody JobApplicationRequest request) {
        JobApplicationResponse created = applicationService.create(user.getUsername(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @Operation(summary = "List your applications (paginated, filter by status, search company/role)")
    public PageResponse<JobApplicationResponse> list(
            @AuthenticationPrincipal UserDetails user,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20, sort = "appliedDate", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return applicationService.list(user.getUsername(), status, search, pageable);
    }

    @GetMapping("/stats")
    @Operation(summary = "Counts by status and follow-ups due for your applications")
    public StatsResponse stats(@AuthenticationPrincipal UserDetails user) {
        return applicationService.stats(user.getUsername());
    }


    @GetMapping("/analytics")
    @Operation(summary = "Funnel, weekly volume, locations, salary and stale analytics "
            + "(funnel from recorded status history)")
    public AnalyticsResponse analytics(@AuthenticationPrincipal UserDetails user) {
        return applicationService.analytics(user.getUsername());
    }

    @GetMapping("/reminders")
    @Operation(summary = "Reminders digest: overdue / due today / next 7 days follow-ups, "
            + "stale applications, interview stage, rule-based suggested actions")
    public RemindersResponse reminders(@AuthenticationPrincipal UserDetails user) {
        return applicationService.reminders(user.getUsername());
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    @Operation(summary = "Download your applications as CSV")
    public ResponseEntity<String> exportCsv(@AuthenticationPrincipal UserDetails user) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"job-applications.csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(applicationService.exportCsv(user.getUsername()));
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Import applications from a CSV file (dryRun=true previews only)")
    public ImportReport importCsv(
            @AuthenticationPrincipal UserDetails user,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "false") boolean dryRun) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty");
        }
        String csvText = new String(file.getBytes(), StandardCharsets.UTF_8);
        return applicationService.importCsv(user.getUsername(), csvText, dryRun);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one of your applications by id")
    public JobApplicationResponse get(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        return applicationService.get(user.getUsername(), id);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Status transitions for one of your applications, oldest first")
    public List<StatusHistoryResponse> history(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        return applicationService.history(user.getUsername(), id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Replace one of your applications")
    public JobApplicationResponse update(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody JobApplicationRequest request) {
        return applicationService.update(user.getUsername(), id, request);
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "Move an application to a new pipeline status")
    public JobApplicationResponse updateStatus(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long id,
            @Valid @RequestBody StatusUpdateRequest request) {
        return applicationService.updateStatus(user.getUsername(), id, request.status());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete one of your applications")
    public ResponseEntity<Void> delete(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long id) {
        applicationService.delete(user.getUsername(), id);
        return ResponseEntity.noContent().build();
    }
}
