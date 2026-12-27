package com.vaibhav.jobtracker.prep;

import com.vaibhav.jobtracker.application.JobApplication;
import com.vaibhav.jobtracker.application.JobApplicationRepository;
import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionRequest;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionResponse;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemRequest;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemResponse;
import com.vaibhav.jobtracker.prep.dto.PrepSummaryResponse;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interview prep per application: a question bank (behavioral / technical /
 * company) with answer notes, self-rated confidence and practiced flags,
 * plus a prep checklist. Every lookup is owner-scoped through the parent
 * application, so another user's ids look exactly like missing ones (404).
 */
@Service
public class InterviewPrepService {

    /** Standard checklist seeded on request; seeding is idempotent by label. */
    static final List<String> DEFAULT_CHECKLIST = List.of(
            "Research the company and role",
            "Re-read the job description and note gaps",
            "Prepare a 2-minute self introduction",
            "Revise core technical topics for the role",
            "Prepare STAR stories for behavioral questions",
            "Prepare questions to ask the interviewer",
            "Check interview link, documents and setup");

    private final JobApplicationRepository applicationRepository;
    private final InterviewQuestionRepository questionRepository;
    private final PrepChecklistItemRepository checklistRepository;
    private final UserRepository userRepository;

    public InterviewPrepService(
            JobApplicationRepository applicationRepository,
            InterviewQuestionRepository questionRepository,
            PrepChecklistItemRepository checklistRepository,
            UserRepository userRepository) {
        this.applicationRepository = applicationRepository;
        this.questionRepository = questionRepository;
        this.checklistRepository = checklistRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public PrepSummaryResponse summary(String ownerEmail, Long applicationId) {
        JobApplication application = requireOwnedApplication(ownerEmail, applicationId);
        List<InterviewQuestion> questions =
                questionRepository.findByApplicationIdOrderByCreatedAtAscIdAsc(applicationId);
        List<PrepChecklistItem> checklist =
                checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(applicationId);
        return summarize(application, questions, checklist);
    }

    /** Pure aggregation, split out so it is unit-testable without the DB. */
    static PrepSummaryResponse summarize(
            JobApplication application,
            List<InterviewQuestion> questions,
            List<PrepChecklistItem> checklist) {
        Map<QuestionCategory, Long> byCategory = new EnumMap<>(QuestionCategory.class);
        for (QuestionCategory category : QuestionCategory.values()) {
            byCategory.put(category, 0L);
        }
        long practiced = 0;
        long confidenceSum = 0;
        long confidenceCount = 0;
        for (InterviewQuestion question : questions) {
            byCategory.merge(question.getCategory(), 1L, Long::sum);
            if (question.isPracticed()) {
                practiced++;
            }
            if (question.getConfidence() != null) {
                confidenceSum += question.getConfidence();
                confidenceCount++;
            }
        }
        Double averageConfidence = confidenceCount == 0
                ? null
                : (double) confidenceSum / confidenceCount;
        long checklistDone = checklist.stream().filter(PrepChecklistItem::isDone).count();
        return new PrepSummaryResponse(
                application.getId(),
                application.getCompany(),
                application.getRole(),
                questions.stream().map(InterviewQuestionResponse::from).toList(),
                byCategory,
                practiced,
                averageConfidence,
                checklist.stream().map(PrepChecklistItemResponse::from).toList(),
                checklistDone,
                checklist.size(),
                "Confidence and practiced flags are self-reported; "
                        + "average confidence covers rated questions only.");
    }

    @Transactional
    public InterviewQuestionResponse createQuestion(
            String ownerEmail, Long applicationId, InterviewQuestionRequest request) {
        JobApplication application = requireOwnedApplication(ownerEmail, applicationId);
        InterviewQuestion question = new InterviewQuestion(application);
        applyQuestion(question, request);
        return InterviewQuestionResponse.from(questionRepository.save(question));
    }

    @Transactional
    public InterviewQuestionResponse updateQuestion(
            String ownerEmail, Long applicationId, Long questionId,
            InterviewQuestionRequest request) {
        requireOwnedApplication(ownerEmail, applicationId);
        InterviewQuestion question = requireQuestion(applicationId, questionId);
        applyQuestion(question, request);
        return InterviewQuestionResponse.from(questionRepository.save(question));
    }

    @Transactional
    public void deleteQuestion(String ownerEmail, Long applicationId, Long questionId) {
        requireOwnedApplication(ownerEmail, applicationId);
        questionRepository.delete(requireQuestion(applicationId, questionId));
    }

    @Transactional
    public PrepChecklistItemResponse createChecklistItem(
            String ownerEmail, Long applicationId, PrepChecklistItemRequest request) {
        JobApplication application = requireOwnedApplication(ownerEmail, applicationId);
        int nextOrder = checklistRepository
                .findByApplicationIdOrderBySortOrderAscIdAsc(applicationId).size();
        PrepChecklistItem item = new PrepChecklistItem(
                application, request.label().trim(), nextOrder);
        item.setDone(Boolean.TRUE.equals(request.done()));
        return PrepChecklistItemResponse.from(checklistRepository.save(item));
    }

    @Transactional
    public PrepChecklistItemResponse updateChecklistItem(
            String ownerEmail, Long applicationId, Long itemId,
            PrepChecklistItemRequest request) {
        requireOwnedApplication(ownerEmail, applicationId);
        PrepChecklistItem item = requireChecklistItem(applicationId, itemId);
        item.setLabel(request.label().trim());
        if (request.done() != null) {
            item.setDone(request.done());
        }
        return PrepChecklistItemResponse.from(checklistRepository.save(item));
    }

    @Transactional
    public PrepChecklistItemResponse toggleChecklistItem(
            String ownerEmail, Long applicationId, Long itemId) {
        requireOwnedApplication(ownerEmail, applicationId);
        PrepChecklistItem item = requireChecklistItem(applicationId, itemId);
        item.setDone(!item.isDone());
        return PrepChecklistItemResponse.from(checklistRepository.save(item));
    }

    @Transactional
    public void deleteChecklistItem(String ownerEmail, Long applicationId, Long itemId) {
        requireOwnedApplication(ownerEmail, applicationId);
        checklistRepository.delete(requireChecklistItem(applicationId, itemId));
    }

    /**
     * Seeds the standard checklist items that are not already present
     * (matched case-insensitively by label), so calling it twice — or after
     * deleting one item and re-seeding — never duplicates. Returns the
     * full checklist afterwards.
     */
    @Transactional
    public List<PrepChecklistItemResponse> seedDefaultChecklist(
            String ownerEmail, Long applicationId) {
        JobApplication application = requireOwnedApplication(ownerEmail, applicationId);
        List<PrepChecklistItem> existing =
                checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(applicationId);
        java.util.Set<String> present = new java.util.HashSet<>();
        for (PrepChecklistItem item : existing) {
            present.add(item.getLabel().toLowerCase(java.util.Locale.ROOT));
        }
        int nextOrder = existing.size();
        for (String label : DEFAULT_CHECKLIST) {
            if (!present.contains(label.toLowerCase(java.util.Locale.ROOT))) {
                checklistRepository.save(new PrepChecklistItem(application, label, nextOrder++));
            }
        }
        return checklistRepository
                .findByApplicationIdOrderBySortOrderAscIdAsc(applicationId)
                .stream()
                .map(PrepChecklistItemResponse::from)
                .toList();
    }

    private void applyQuestion(InterviewQuestion question, InterviewQuestionRequest request) {
        question.setCategory(request.category() == null
                ? QuestionCategory.TECHNICAL
                : request.category());
        question.setQuestion(request.question().trim());
        question.setAnswerNotes(blankToNull(request.answerNotes()));
        question.setConfidence(request.confidence());
        question.setPracticed(Boolean.TRUE.equals(request.practiced()));
    }

    private InterviewQuestion requireQuestion(Long applicationId, Long questionId) {
        return questionRepository.findByIdAndApplicationId(questionId, applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Interview question " + questionId + " not found"));
    }

    private PrepChecklistItem requireChecklistItem(Long applicationId, Long itemId) {
        return checklistRepository.findByIdAndApplicationId(itemId, applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Checklist item " + itemId + " not found"));
    }

    private JobApplication requireOwnedApplication(String ownerEmail, Long applicationId) {
        AppUser owner = userRepository.findByEmailIgnoreCase(ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return applicationRepository.findByIdAndOwnerId(applicationId, owner.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Job application " + applicationId + " not found"));
    }

    private static String blankToNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
