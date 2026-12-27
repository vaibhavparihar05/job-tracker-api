package com.vaibhav.jobtracker.application;

import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.AnalyticsResponse;
import com.vaibhav.jobtracker.application.dto.ImportReport;
import com.vaibhav.jobtracker.application.dto.RemindersResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.application.dto.StatusHistoryResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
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
    private final ApplicationStatusHistoryRepository historyRepository;
    private final UserRepository userRepository;

    public JobApplicationService(
            JobApplicationRepository applicationRepository,
            ApplicationStatusHistoryRepository historyRepository,
            UserRepository userRepository) {
        this.applicationRepository = applicationRepository;
        this.historyRepository = historyRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public JobApplicationResponse create(String ownerEmail, JobApplicationRequest request) {
        AppUser owner = requireUser(ownerEmail);
        JobApplication application = new JobApplication(owner);
        applyRequest(application, request);
        JobApplication saved = applicationRepository.save(application);
        recordTransition(saved, null, saved.getStatus());
        return JobApplicationResponse.from(saved);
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
        ApplicationStatus previousStatus = application.getStatus();
        applyRequest(application, request);
        JobApplication saved = applicationRepository.save(application);
        if (saved.getStatus() != previousStatus) {
            recordTransition(saved, previousStatus, saved.getStatus());
        }
        return JobApplicationResponse.from(saved);
    }

    @Transactional
    public JobApplicationResponse updateStatus(String ownerEmail, Long id, ApplicationStatus status) {
        JobApplication application = requireOwnedApplication(ownerEmail, id);
        ApplicationStatus previousStatus = application.getStatus();
        application.setStatus(status);
        JobApplication saved = applicationRepository.save(application);
        // A no-op move to the same status is not a transition; recording it
        // would pad the timeline with entries where nothing changed.
        if (status != previousStatus) {
            recordTransition(saved, previousStatus, status);
        }
        return JobApplicationResponse.from(saved);
    }

    /** Status transitions for one owned application, oldest first. */
    @Transactional(readOnly = true)
    public List<StatusHistoryResponse> history(String ownerEmail, Long id) {
        JobApplication application = requireOwnedApplication(ownerEmail, id);
        return historyRepository
                .findByApplicationIdOrderByChangedAtAscIdAsc(application.getId())
                .stream()
                .map(StatusHistoryResponse::from)
                .toList();
    }

    private void recordTransition(
            JobApplication application, ApplicationStatus from, ApplicationStatus to) {
        historyRepository.save(new ApplicationStatusHistory(application, from, to));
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


    static final int ANALYTICS_WEEKS = 8;
    static final int STALE_AFTER_DAYS = 14;
    private static final int STALE_LIST_CAP = 20;
    private static final int TOP_LOCATIONS_CAP = 5;
    private static final List<ApplicationStatus> ACTIVE_STATUSES = List.of(
            ApplicationStatus.APPLIED,
            ApplicationStatus.SCREENING,
            ApplicationStatus.INTERVIEW);

    /**
     * Analytics over the owner's applications. Computed in memory from the
     * owner's rows — right-sized for a personal tracker; a shared deployment
     * would push these aggregates into SQL.
     */
    @Transactional(readOnly = true)
    public AnalyticsResponse analytics(String ownerEmail) {
        AppUser owner = requireUser(ownerEmail);
        List<JobApplication> apps =
                applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(owner.getId());
        List<ApplicationStatusHistory> history = historyRepository.findByOwnerId(owner.getId());
        return computeAnalytics(apps, history, LocalDate.now(), Instant.now());
    }

    /** No-history overload: funnel falls back to the current-status snapshot. */
    static AnalyticsResponse computeAnalytics(
            List<JobApplication> apps, LocalDate today, Instant now) {
        return computeAnalytics(apps, List.of(), today, now);
    }

    static AnalyticsResponse computeAnalytics(
            List<JobApplication> apps,
            List<ApplicationStatusHistory> history,
            LocalDate today,
            Instant now) {
        // Reached stages per application: every status it has ever held
        // (recorded transitions) plus its current status. An application
        // rejected after interviewing is now credited to screening and
        // interview. Applications predating the history table only have a
        // backfilled entry, so their earlier stages stay uncredited — the
        // note in the payload says so. Stage order still implies earlier
        // stages (INTERVIEW implies SCREENING was passed) for rows created
        // directly at a later stage, e.g. via CSV import.
        Map<Long, Set<ApplicationStatus>> heldByApp = new HashMap<>();
        for (ApplicationStatusHistory entry : history) {
            if (entry.getApplication() != null && entry.getApplication().getId() != null) {
                heldByApp.computeIfAbsent(entry.getApplication().getId(), k -> new HashSet<>())
                        .add(entry.getToStatus());
            }
        }
        long reachedScreening = 0;
        long reachedInterview = 0;
        long offer = 0;
        for (JobApplication app : apps) {
            Set<ApplicationStatus> held =
                    new HashSet<>(heldByApp.getOrDefault(app.getId(), Set.of()));
            if (app.getStatus() != null) {
                held.add(app.getStatus());
            }
            if (held.contains(ApplicationStatus.OFFER)) {
                offer++;
            }
            if (held.contains(ApplicationStatus.INTERVIEW)
                    || held.contains(ApplicationStatus.OFFER)) {
                reachedInterview++;
            }
            if (held.contains(ApplicationStatus.SCREENING)
                    || held.contains(ApplicationStatus.INTERVIEW)
                    || held.contains(ApplicationStatus.OFFER)) {
                reachedScreening++;
            }
        }
        AnalyticsResponse.Funnel funnel = new AnalyticsResponse.Funnel(
                apps.size(), reachedScreening, reachedInterview, offer,
                rate(reachedScreening, apps.size()),
                rate(reachedInterview, reachedScreening),
                rate(offer, reachedInterview),
                rate(offer, apps.size()));

        LocalDate currentWeekStart =
                today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        Map<LocalDate, Long> perWeek = new TreeMap<>();
        for (int i = ANALYTICS_WEEKS - 1; i >= 0; i--) {
            perWeek.put(currentWeekStart.minusWeeks(i), 0L);
        }
        for (JobApplication app : apps) {
            if (app.getAppliedDate() == null) {
                continue;
            }
            LocalDate weekStart = app.getAppliedDate()
                    .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            perWeek.computeIfPresent(weekStart, (week, count) -> count + 1);
        }
        List<AnalyticsResponse.WeekBucket> weeks = perWeek.entrySet().stream()
                .map(entry -> new AnalyticsResponse.WeekBucket(entry.getKey(), entry.getValue()))
                .toList();

        Map<String, AnalyticsResponse.LocationCount> locations = new LinkedHashMap<>();
        for (JobApplication app : apps) {
            String location = app.getLocation();
            if (location == null || location.isBlank()) {
                continue;
            }
            String display = location.trim();
            locations.compute(display.toLowerCase(Locale.ROOT), (key, existing) ->
                    existing == null
                            ? new AnalyticsResponse.LocationCount(display, 1)
                            : new AnalyticsResponse.LocationCount(
                                    existing.location(), existing.count() + 1));
        }
        List<AnalyticsResponse.LocationCount> topLocations = locations.values().stream()
                .sorted(Comparator
                        .comparingLong(AnalyticsResponse.LocationCount::count).reversed()
                        .thenComparing(AnalyticsResponse.LocationCount::location,
                                String.CASE_INSENSITIVE_ORDER))
                .limit(TOP_LOCATIONS_CAP)
                .toList();

        List<BigDecimal> mins = apps.stream()
                .map(JobApplication::getSalaryMin).filter(v -> v != null).sorted().toList();
        List<BigDecimal> maxes = apps.stream()
                .map(JobApplication::getSalaryMax).filter(v -> v != null).sorted().toList();
        AnalyticsResponse.SalaryStats salary = new AnalyticsResponse.SalaryStats(
                mins.size(), median(mins),
                maxes.size(), median(maxes),
                mins.isEmpty() ? null : mins.get(0),
                maxes.isEmpty() ? null : maxes.get(maxes.size() - 1));

        Instant staleBefore = now.minus(Duration.ofDays(STALE_AFTER_DAYS));
        List<JobApplication> stale = apps.stream()
                .filter(app -> ACTIVE_STATUSES.contains(app.getStatus()))
                .filter(app -> app.getUpdatedAt() != null
                        && !app.getUpdatedAt().isAfter(staleBefore))
                .sorted(Comparator.comparing(JobApplication::getUpdatedAt))
                .toList();
        List<AnalyticsResponse.StaleApplication> staleList = stale.stream()
                .limit(STALE_LIST_CAP)
                .map(app -> new AnalyticsResponse.StaleApplication(
                        app.getId(), app.getCompany(), app.getRole(), app.getStatus(),
                        app.getUpdatedAt(),
                        Duration.between(app.getUpdatedAt(), now).toDays()))
                .toList();

        return new AnalyticsResponse(
                now, apps.size(), funnel, weeks, topLocations, salary,
                stale.size(), staleList,
                "Funnel uses recorded status history: an application rejected "
                        + "after interviewing is credited to the stages it passed. "
                        + "Applications created before status history existed only "
                        + "have a backfilled entry, so stages they passed earlier "
                        + "are not credited and rates for those rows remain a floor.");
    }


    static final int REMINDER_WINDOW_DAYS = 7;
    private static final int REMINDER_LIST_CAP = 20;

    /**
     * Reminders digest over the owner's applications: follow-ups overdue /
     * due today / due in the next 7 days, stale active applications, and
     * everything currently at interview stage, each with a rule-based
     * suggested action. Read-only; nothing is sent anywhere.
     */
    @Transactional(readOnly = true)
    public RemindersResponse reminders(String ownerEmail) {
        AppUser owner = requireUser(ownerEmail);
        List<JobApplication> apps =
                applicationRepository.findByOwnerIdOrderByAppliedDateDescIdDesc(owner.getId());
        return computeReminders(apps, LocalDate.now(), Instant.now());
    }

    static RemindersResponse computeReminders(
            List<JobApplication> apps, LocalDate today, Instant now) {
        // Follow-up groups: open applications only (closed statuses never
        // need a follow-up — same rule as the stats followUpsDue count).
        List<JobApplication> openWithDate = apps.stream()
                .filter(app -> !CLOSED_STATUSES.contains(app.getStatus()))
                .filter(app -> app.getFollowUpDate() != null)
                .sorted(Comparator.comparing(JobApplication::getFollowUpDate)
                        .thenComparing(JobApplication::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        List<JobApplication> overdue = openWithDate.stream()
                .filter(app -> app.getFollowUpDate().isBefore(today)).toList();
        List<JobApplication> dueToday = openWithDate.stream()
                .filter(app -> app.getFollowUpDate().isEqual(today)).toList();
        LocalDate windowEnd = today.plusDays(REMINDER_WINDOW_DAYS);
        List<JobApplication> dueNext7 = openWithDate.stream()
                .filter(app -> app.getFollowUpDate().isAfter(today)
                        && !app.getFollowUpDate().isAfter(windowEnd))
                .toList();

        Instant staleBefore = now.minus(Duration.ofDays(STALE_AFTER_DAYS));
        List<JobApplication> stale = apps.stream()
                .filter(app -> ACTIVE_STATUSES.contains(app.getStatus()))
                .filter(app -> app.getUpdatedAt() != null
                        && !app.getUpdatedAt().isAfter(staleBefore))
                .sorted(Comparator.comparing(JobApplication::getUpdatedAt))
                .toList();

        List<JobApplication> interviewStage = apps.stream()
                .filter(app -> app.getStatus() == ApplicationStatus.INTERVIEW)
                .sorted(Comparator
                        .comparing(JobApplication::getFollowUpDate,
                                Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(JobApplication::getId,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        List<String> suggestedActions = new ArrayList<>();
        if (!overdue.isEmpty()) {
            suggestedActions.add("Send " + overdue.size() + " overdue follow-up"
                    + plural(overdue.size()) + " today, oldest first.");
        }
        if (!dueToday.isEmpty()) {
            suggestedActions.add("Follow up on " + dueToday.size()
                    + " application" + plural(dueToday.size()) + " due today.");
        }
        if (!interviewStage.isEmpty()) {
            suggestedActions.add("Prepare for " + interviewStage.size()
                    + " interview-stage application" + plural(interviewStage.size())
                    + " — confirm the schedule and revise the role's core topics.");
        }
        if (!stale.isEmpty()) {
            suggestedActions.add(stale.size() + " active application" + plural(stale.size())
                    + " untouched for " + STALE_AFTER_DAYS
                    + "+ days — send a nudge or close them out.");
        }
        if (!dueNext7.isEmpty()) {
            suggestedActions.add(dueNext7.size() + " follow-up" + plural(dueNext7.size())
                    + " coming up in the next " + REMINDER_WINDOW_DAYS + " days.");
        }
        if (suggestedActions.isEmpty()) {
            suggestedActions.add("Nothing needs attention right now — "
                    + "no overdue or upcoming follow-ups, nothing stale, "
                    + "nothing at interview stage.");
        }

        return new RemindersResponse(
                now, today,
                overdue.size(), reminderItems(overdue, today),
                dueToday.size(), reminderItems(dueToday, today),
                dueNext7.size(), reminderItems(dueNext7, today),
                stale.size(),
                stale.stream().limit(REMINDER_LIST_CAP)
                        .map(app -> new RemindersResponse.StaleItem(
                                app.getId(), app.getCompany(), app.getRole(), app.getStatus(),
                                app.getUpdatedAt(),
                                Duration.between(app.getUpdatedAt(), now).toDays(),
                                staleAction(app, now)))
                        .toList(),
                interviewStage.size(), reminderItems(interviewStage, today),
                suggestedActions,
                "Rule-based digest from stored follow-up dates, status and "
                        + "last-update time only; nothing is emailed or sent. "
                        + "There is no interview-date field, so the interview-stage "
                        + "list shows stage, not schedule. Lists are capped at "
                        + REMINDER_LIST_CAP + " per group; counts are exact.");
    }

    private static List<RemindersResponse.ReminderItem> reminderItems(
            List<JobApplication> apps, LocalDate today) {
        return apps.stream().limit(REMINDER_LIST_CAP)
                .map(app -> new RemindersResponse.ReminderItem(
                        app.getId(), app.getCompany(), app.getRole(), app.getStatus(),
                        app.getFollowUpDate(),
                        app.getFollowUpDate() == null ? null
                                : ChronoUnit.DAYS.between(today, app.getFollowUpDate()),
                        reminderAction(app, today)))
                .toList();
    }

    /** Fixed rule-based suggestion; wording depends only on status and dates. */
    private static String reminderAction(JobApplication app, LocalDate today) {
        if (app.getStatus() == ApplicationStatus.INTERVIEW) {
            return "Interview stage — confirm the schedule, prepare, "
                    + "and send a thank-you / status check after the round.";
        }
        if (app.getFollowUpDate() == null) {
            return "Set a follow-up date so this application surfaces in reminders.";
        }
        long days = ChronoUnit.DAYS.between(today, app.getFollowUpDate());
        if (days < 0) {
            long overdueDays = -days;
            return "Follow up today — " + overdueDays + " day" + plural(overdueDays)
                    + " overdue. A short polite nudge; then set the next follow-up date.";
        }
        if (days == 0) {
            return "Follow up today with a short status-check message.";
        }
        return "Follow-up due in " + days + " day" + plural(days)
                + " — no action needed yet; prepare a short nudge.";
    }

    private static String staleAction(JobApplication app, Instant now) {
        long days = Duration.between(app.getUpdatedAt(), now).toDays();
        return "No update in " + days + " days — send a nudge, "
                + "or close it as rejected/withdrawn if it has gone quiet.";
    }

    private static String plural(long count) {
        return count == 1 ? "" : "s";
    }

    private static Double rate(long numerator, long denominator) {
        return denominator == 0 ? null : (double) numerator / denominator;
    }

    private static BigDecimal median(List<BigDecimal> sorted) {
        if (sorted.isEmpty()) {
            return null;
        }
        int middle = sorted.size() / 2;
        if (sorted.size() % 2 == 1) {
            return sorted.get(middle);
        }
        return sorted.get(middle - 1).add(sorted.get(middle))
                .divide(BigDecimal.valueOf(2));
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
                    JobApplication saved = applicationRepository.save(application);
                    recordTransition(saved, null, saved.getStatus());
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
