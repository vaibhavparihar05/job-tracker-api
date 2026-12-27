package com.vaibhav.jobtracker.prep.dto;

import com.vaibhav.jobtracker.prep.QuestionCategory;
import java.util.List;
import java.util.Map;

/**
 * Everything the prep page needs for one application in one call:
 * the question bank, the checklist, and honest progress counts.
 * {@code averageConfidence} averages only rated questions and is null
 * when none are rated; readiness is self-reported, not measured skill.
 */
public record PrepSummaryResponse(
        Long applicationId,
        String company,
        String role,
        List<InterviewQuestionResponse> questions,
        Map<QuestionCategory, Long> questionsByCategory,
        long practicedCount,
        Double averageConfidence,
        List<PrepChecklistItemResponse> checklist,
        long checklistDone,
        long checklistTotal,
        String note) {
}
