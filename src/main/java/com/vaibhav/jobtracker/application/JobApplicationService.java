package com.vaibhav.jobtracker.application;

import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.ImportReport;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class JobApplicationService {

    private static final List<ApplicationStatus> CLOSED_STATUSES = List.of(
            ApplicationStatus.OFFER,
            ApplicationStatus.REJECTED,
            ApplicationStatus.WITHDRAWN);

    private final JobApplicationRepository applicationRepository;
    private final UserRepository userRepository;

    public JobApplicationService(
            JobApplicationRepository applicationRepository, UserRepository userRepository) {
        this.applicationRepository = applicationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public JobApplicationResponse create(String ownerEmail, JobApplicationRequest request) {
        AppUser owner = requireUser(ownerEmail);
        JobApplication application = new JobApplication(owner);
        applyRequest(application, request);
        return JobApplicationResponse.from(applicationRepository.save(application));
    }

    @Transactional(readOnly = true)
    public PageResponse<JobApplicationResponse> list(
            String ownerEmail, ApplicationStatus status, String search, Pageable pageable) {
        AppUser owner = requireUser(ownerEmail);
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        Page<JobApplication> page = applicationRepository.searchByOwner(
                owner.getId(), status, normalizedSearch, pageable);
        return PageResponse.from(page, JobApplicationResponse::from);
    }

    @Transactional(readOnly = true)
    public JobApplicationResponse get(String ownerEmail, Long id) {
        return JobApplicationResponse.from(requireOwnedApplication(ownerEmail, id));
    }

    @Transactional
    public JobApplicationResponse update(String ownerEmail, Long id, JobApplicationRequest request) {
        JobApplication application = requireOwnedApplication(ownerEmail, id);
        applyRequest(application, request);
        return JobApplicationResponse.from(applicationRepository.save(application));
    }

    @Transactional
    public JobApplicationResponse updateStatus(String ownerEmail, Long id, ApplicationStatus status) {
        JobApplication application = requireOwnedApplication(ownerEmail, id);
        application.setStatus(status);
        return JobApplicationResponse.from(applicationRepository.save(application));
    }

    @Transactional
    public void delete(String ownerEmail, Long id) {
        applicationRepository.delete(requireOwnedApplication(ownerEmail, id));
    }

    @Transactional(readOnly = true)
    public StatsResponse stats(String ownerEmail) {
        AppUser owner = requireUser(ownerEmail);
        Map<ApplicationStatus, Long> byStatus = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            byStatus.put(status, applicationRepository.countByOwnerIdAndStatus(owner.getId(), status));
        }
        long followUpsDue = applicationRepository.countFollowUpsDue(
                owner.getId(), LocalDate.now(), CLOSED_STATUSES);
        return new StatsResponse(
                applicationRepository.countByOwnerId(owner.getId()), byStatus, followUpsDue);
    }


    static final List<String> CSV_COLUMNS = List.of(
            "company", "role", "location", "jobUrl", "status",
            "appliedDate", "followUpDate", "salaryMin", "salaryMax", "notes");
    private static final int MAX_IMPORT_ROWS = 1000;

    /** CSV of the owner's applications only, newest first. */
    @Transactional(readOnly = true)
    public String exportCsv(String ownerEmail) {
        AppUser owner = requireUser(ownerEmail);
        StringBuilder csv = new StringBuilder(String.join(",", CSV_COLUMNS)).append("\r\n");
        for (JobApplication app :
                applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(owner.getId())) {
            List<String> cells = List.of(
                    nullToEmpty(app.getCompany()),
                    nullToEmpty(app.getRole()),
                    nullToEmpty(app.getLocation()),
                    nullToEmpty(app.getJobUrl()),
                    app.getStatus() != null ? app.getStatus().name() : "",
                    app.getAppliedDate() != null ? app.getAppliedDate().toString() : "",
                    app.getFollowUpDate() != null ? app.getFollowUpDate().toString() : "",
                    app.getSalaryMin() != null ? app.getSalaryMin().toPlainString() : "",
                    app.getSalaryMax() != null ? app.getSalaryMax().toPlainString() : "",
                    nullToEmpty(app.getNotes()));
            csv.append(String.join(",", cells.stream().map(CsvSupport::escape).toList()))
                    .append("\r\n");
        }
        return csv.toString();
    }

    /**
     * Imports applications from CSV with the export header (company and role
     * columns required, the rest optional). Rows are validated with the same
     * rules as the create endpoint; invalid rows are reported, not fatal.
     * Duplicates — same company + role + appliedDate (case-insensitive),
     * against existing applications or earlier rows in the file — are
     * skipped. With {@code dryRun} nothing is saved.
     */
    @Transactional
    public ImportReport importCsv(String ownerEmail, String csvText, boolean dryRun) {
        AppUser owner = requireUser(ownerEmail);
        if (csvText == null || csvText.isBlank()) {
            throw new IllegalArgumentException("CSV file is empty");
        }
        List<List<String>> rows = CsvSupport.parse(csvText);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty");
        }
        Map<String, Integer> columns = headerIndex(rows.get(0));
        List<List<String>> dataRows = rows.subList(1, rows.size());
        if (dataRows.size() > MAX_IMPORT_ROWS) {
            throw new IllegalArgumentException(
                    "CSV has " + dataRows.size() + " rows; the limit is " + MAX_IMPORT_ROWS);
        }

        Set<String> seen = new HashSet<>();
        for (JobApplication existing :
                applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(owner.getId())) {
            seen.add(dedupeKey(existing.getCompany(), existing.getRole(), existing.getAppliedDate()));
        }

        int imported = 0;
        int skippedDuplicates = 0;
        List<ImportReport.RowError> errors = new ArrayList<>();
        for (int i = 0; i < dataRows.size(); i++) {
            int rowNumber = i + 2; // header is row 1, as in a spreadsheet
            try {
                JobApplicationRequest request = parseRow(dataRows.get(i), columns);
                LocalDate appliedDate =
                        request.appliedDate() != null ? request.appliedDate() : LocalDate.now();
                if (!seen.add(dedupeKey(request.company(), request.role(), appliedDate))) {
                    skippedDuplicates++;
                    continue;
                }
                if (!dryRun) {
                    JobApplication application = new JobApplication(owner);
                    applyRequest(application, request);
                    applicationRepository.save(application);
                }
                imported++;
            } catch (IllegalArgumentException ex) {
                errors.add(new ImportReport.RowError(rowNumber, ex.getMessage()));
            }
        }
        return new ImportReport(dryRun, dataRows.size(), imported, skippedDuplicates, errors);
    }

    private Map<String, Integer> headerIndex(List<String> header) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String name = header.get(i).trim();
            for (String known : CSV_COLUMNS) {
                if (known.equalsIgnoreCase(name)) {
                    columns.put(known, i);
                }
            }
        }
        if (!columns.containsKey("company") || !columns.containsKey("role")) {
            throw new IllegalArgumentException(
                    "CSV header must include at least company and role columns; expected: "
                            + String.join(",", CSV_COLUMNS));
        }
        return columns;
    }

    private JobApplicationRequest parseRow(List<String> row, Map<String, Integer> columns) {
        String company = cell(row, columns, "company");
        String role = cell(row, columns, "role");
        String location = cell(row, columns, "location");
        String jobUrl = cell(row, columns, "jobUrl");
        String notes = cell(row, columns, "notes");
        requireMaxLength("company", company, 150);
        requireMaxLength("role", role, 150);
        requireMaxLength("location", location, 150);
        requireMaxLength("jobUrl", jobUrl, 1000);
        requireMaxLength("notes", notes, 5000);
        if (company == null || company.isBlank()) {
            throw new IllegalArgumentException("company is required");
        }
        if (role == null || role.isBlank()) {
            throw new IllegalArgumentException("role is required");
        }
        if (jobUrl != null && !jobUrl.isBlank()
                && !jobUrl.trim().matches("^https?://.+")) {
            throw new IllegalArgumentException("jobUrl must start with http:// or https://");
        }
        ApplicationStatus status = parseStatus(cell(row, columns, "status"));
        LocalDate appliedDate = parseDate("appliedDate", cell(row, columns, "appliedDate"));
        LocalDate followUpDate = parseDate("followUpDate", cell(row, columns, "followUpDate"));
        BigDecimal salaryMin = parseSalary("salaryMin", cell(row, columns, "salaryMin"));
        BigDecimal salaryMax = parseSalary("salaryMax", cell(row, columns, "salaryMax"));
        if (salaryMin != null && salaryMax != null && salaryMax.compareTo(salaryMin) < 0) {
            throw new IllegalArgumentException("salaryMax must be greater than or equal to salaryMin");
        }
        return new JobApplicationRequest(
                company.trim(), role.trim(), blankToNull(location), blankToNull(jobUrl),
                status, appliedDate, followUpDate, salaryMin, salaryMax, blankToNull(notes));
    }

    private String cell(List<String> row, Map<String, Integer> columns, String name) {
        Integer index = columns.get(name);
        if (index == null || index >= row.size()) {
            return null;
        }
        return CsvSupport.unescapeGuard(row.get(index));
    }

    private void requireMaxLength(String field, String value, int max) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(field + " must be at most " + max + " characters");
        }
    }

    private ApplicationStatus parseStatus(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return ApplicationStatus.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "status '" + value.trim() + "' is not one of "
                            + List.of(ApplicationStatus.values()));
        }
    }

    private LocalDate parseDate(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException(field + " must be a date like 2026-12-27");
        }
    }

    private BigDecimal parseSalary(String field, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            BigDecimal salary = new BigDecimal(value.trim().replace(",", ""));
            if (salary.signum() < 0) {
                throw new IllegalArgumentException(field + " cannot be negative");
            }
            return salary;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(field + " must be a number");
        }
    }

    private String dedupeKey(String company, String role, LocalDate appliedDate) {
        return company.trim().toLowerCase(Locale.ROOT) + "|"
                + role.trim().toLowerCase(Locale.ROOT) + "|" + appliedDate;
    }

    private String nullToEmpty(String value) {
        return value != null ? value : "";
    }

    private JobApplication requireOwnedApplication(String ownerEmail, Long id) {
        AppUser owner = requireUser(ownerEmail);
        // Scoped lookup: another user's application looks exactly like a missing one (404),
        // so ids cannot be probed to learn about other users' data.
        return applicationRepository.findByIdAndOwnerId(id, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Job application " + id + " not found"));
    }

    private AppUser requireUser(String email) {
        return userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private void applyRequest(JobApplication application, JobApplicationRequest request) {
        if (request.salaryMin() != null && request.salaryMax() != null
                && request.salaryMax().compareTo(request.salaryMin()) < 0) {
            throw new IllegalArgumentException("salaryMax must be greater than or equal to salaryMin");
        }
        application.setCompany(request.company().trim());
        application.setRole(request.role().trim());
        application.setLocation(blankToNull(request.location()));
        application.setJobUrl(blankToNull(request.jobUrl()));
        application.setStatus(request.status() != null ? request.status() : ApplicationStatus.APPLIED);
        application.setAppliedDate(request.appliedDate() != null ? request.appliedDate() : LocalDate.now());
        application.setFollowUpDate(request.followUpDate());
        application.setSalaryMin(request.salaryMin());
        application.setSalaryMax(request.salaryMax());
        application.setNotes(blankToNull(request.notes()));
    }

    private String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
