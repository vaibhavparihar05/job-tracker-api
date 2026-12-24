package com.vaibhav.jobtracker.application;

import com.vaibhav.jobtracker.application.dto.JobApplicationRequest;
import com.vaibhav.jobtracker.application.dto.JobApplicationResponse;
import com.vaibhav.jobtracker.application.dto.StatsResponse;
import com.vaibhav.jobtracker.common.PageResponse;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
