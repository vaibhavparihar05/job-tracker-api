package com.vaibhav.jobtracker.prep;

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
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionRequest;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionResponse;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemRequest;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemResponse;
import com.vaibhav.jobtracker.prep.dto.PrepSummaryResponse;
import com.vaibhav.jobtracker.user.AppUser;
import com.vaibhav.jobtracker.user.UserRepository;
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
class InterviewPrepServiceTest {

    @Mock
    private JobApplicationRepository applicationRepository;

    @Mock
    private InterviewQuestionRepository questionRepository;

    @Mock
    private PrepChecklistItemRepository checklistRepository;

    @Mock
    private UserRepository userRepository;

    private InterviewPrepService service;
    private JobApplication application;

    @BeforeEach
    void setUp() {
        service = new InterviewPrepService(
                applicationRepository, questionRepository, checklistRepository, userRepository);
        AppUser owner = new AppUser("Vaibhav Parihar", "vaibhav@example.com", "hashed");
        ReflectionTestUtils.setField(owner, "id", 1L);
        application = new JobApplication(owner);
        ReflectionTestUtils.setField(application, "id", 10L);
        application.setCompany("Acme");
        application.setRole("Java Developer");
        lenient().when(userRepository.findByEmailIgnoreCase("vaibhav@example.com"))
                .thenReturn(Optional.of(owner));
        lenient().when(applicationRepository.findByIdAndOwnerId(10L, 1L))
                .thenReturn(Optional.of(application));
    }

    private InterviewQuestion question(
            QuestionCategory category, Integer confidence, boolean practiced) {
        InterviewQuestion q = new InterviewQuestion(application);
        q.setCategory(category);
        q.setQuestion("Q?");
        q.setConfidence(confidence);
        q.setPracticed(practiced);
        return q;
    }

    @Test
    void summaryAggregatesCategoriesPracticedConfidenceAndChecklist() {
        when(questionRepository.findByApplicationIdOrderByCreatedAtAscIdAsc(10L))
                .thenReturn(List.of(
                        question(QuestionCategory.TECHNICAL, 4, true),
                        question(QuestionCategory.TECHNICAL, 2, false),
                        question(QuestionCategory.BEHAVIORAL, null, true)));
        PrepChecklistItem done = new PrepChecklistItem(application, "Research", 0);
        done.setDone(true);
        when(checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(10L))
                .thenReturn(List.of(done, new PrepChecklistItem(application, "Mock", 1)));

        PrepSummaryResponse summary = service.summary("vaibhav@example.com", 10L);

        assertThat(summary.company()).isEqualTo("Acme");
        assertThat(summary.questionsByCategory())
                .containsEntry(QuestionCategory.TECHNICAL, 2L)
                .containsEntry(QuestionCategory.BEHAVIORAL, 1L)
                .containsEntry(QuestionCategory.COMPANY, 0L);
        assertThat(summary.practicedCount()).isEqualTo(2);
        // Average covers rated questions only: (4 + 2) / 2.
        assertThat(summary.averageConfidence()).isEqualTo(3.0);
        assertThat(summary.checklistDone()).isEqualTo(1);
        assertThat(summary.checklistTotal()).isEqualTo(2);
    }

    @Test
    void summaryWithNothingRatedHasNullAverageConfidence() {
        when(questionRepository.findByApplicationIdOrderByCreatedAtAscIdAsc(10L))
                .thenReturn(List.of(question(QuestionCategory.COMPANY, null, false)));
        when(checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(10L))
                .thenReturn(List.of());

        PrepSummaryResponse summary = service.summary("vaibhav@example.com", 10L);

        assertThat(summary.averageConfidence()).isNull();
        assertThat(summary.checklistTotal()).isZero();
    }

    @Test
    void otherUsersApplicationIs404AndNothingIsSaved() {
        when(applicationRepository.findByIdAndOwnerId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createQuestion(
                "vaibhav@example.com", 99L,
                new InterviewQuestionRequest(null, "Why us?", null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(questionRepository, never()).save(any());
    }

    @Test
    void createQuestionDefaultsCategoryTrimsAndNullsBlankNotes() {
        when(questionRepository.save(any(InterviewQuestion.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InterviewQuestionResponse created = service.createQuestion(
                "vaibhav@example.com", 10L,
                new InterviewQuestionRequest(null, "  Explain JPA  ", "   ", 3, true));

        assertThat(created.category()).isEqualTo(QuestionCategory.TECHNICAL);
        assertThat(created.question()).isEqualTo("Explain JPA");
        assertThat(created.answerNotes()).isNull();
        assertThat(created.confidence()).isEqualTo(3);
        assertThat(created.practiced()).isTrue();
    }

    @Test
    void questionFromAnotherApplicationIs404OnUpdateAndDelete() {
        when(questionRepository.findByIdAndApplicationId(5L, 10L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateQuestion(
                "vaibhav@example.com", 10L, 5L,
                new InterviewQuestionRequest(
                        QuestionCategory.COMPANY, "Why us?", null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.deleteQuestion("vaibhav@example.com", 10L, 5L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(questionRepository, never()).save(any());
        verify(questionRepository, never()).delete(any());
    }

    @Test
    void toggleChecklistItemFlipsDoneBothWays() {
        PrepChecklistItem item = new PrepChecklistItem(application, "Research", 0);
        when(checklistRepository.findByIdAndApplicationId(7L, 10L))
                .thenReturn(Optional.of(item));
        when(checklistRepository.save(any(PrepChecklistItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.toggleChecklistItem("vaibhav@example.com", 10L, 7L).done()).isTrue();
        assertThat(service.toggleChecklistItem("vaibhav@example.com", 10L, 7L).done()).isFalse();
    }

    @Test
    void seedDefaultsIsIdempotentAndSkipsExistingLabelsCaseInsensitively() {
        PrepChecklistItem existing = new PrepChecklistItem(
                application, "research the company and role", 0);
        when(checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(10L))
                .thenReturn(List.of(existing), List.of(existing));
        when(checklistRepository.save(any(PrepChecklistItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.seedDefaultChecklist("vaibhav@example.com", 10L);

        ArgumentCaptor<PrepChecklistItem> captor =
                ArgumentCaptor.forClass(PrepChecklistItem.class);
        verify(checklistRepository,
                org.mockito.Mockito.times(InterviewPrepService.DEFAULT_CHECKLIST.size() - 1))
                .save(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(PrepChecklistItem::getLabel)
                .doesNotContain("Research the company and role");
        // New items continue after the existing sort order.
        assertThat(captor.getAllValues().get(0).getSortOrder()).isEqualTo(1);
    }

    @Test
    void createChecklistItemAppendsAfterExistingItems() {
        when(checklistRepository.findByApplicationIdOrderBySortOrderAscIdAsc(10L))
                .thenReturn(List.of(
                        new PrepChecklistItem(application, "A", 0),
                        new PrepChecklistItem(application, "B", 1)));
        when(checklistRepository.save(any(PrepChecklistItem.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PrepChecklistItemResponse created = service.createChecklistItem(
                "vaibhav@example.com", 10L, new PrepChecklistItemRequest("  Mock round  ", null));

        assertThat(created.label()).isEqualTo("Mock round");
        assertThat(created.sortOrder()).isEqualTo(2);
        assertThat(created.done()).isFalse();
    }
}
