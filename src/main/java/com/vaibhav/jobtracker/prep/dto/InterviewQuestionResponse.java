package com.vaibhav.jobtracker.prep.dto;

import com.vaibhav.jobtracker.prep.InterviewQuestion;
import com.vaibhav.jobtracker.prep.QuestionCategory;
import java.time.Instant;

public record InterviewQuestionResponse(
        Long id,
        Long applicationId,
        QuestionCategory category,
        String question,
        String answerNotes,
        Integer confidence,
        boolean practiced,
        Instant createdAt,
        Instant updatedAt) {

    public static InterviewQuestionResponse from(InterviewQuestion q) {
        return new InterviewQuestionResponse(
                q.getId(),
                q.getApplication().getId(),
                q.getCategory(),
                q.getQuestion(),
                q.getAnswerNotes(),
                q.getConfidence(),
                q.isPracticed(),
                q.getCreatedAt(),
                q.getUpdatedAt());
    }
}
