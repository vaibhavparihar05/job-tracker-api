package com.vaibhav.jobtracker.prep.dto;

import com.vaibhav.jobtracker.prep.QuestionCategory;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InterviewQuestionRequest(
        QuestionCategory category,

        @NotBlank(message = "Question is required")
        @Size(max = 500, message = "Question must be at most 500 characters")
        String question,

        @Size(max = 5000, message = "Answer notes must be at most 5000 characters")
        String answerNotes,

        @Min(value = 1, message = "Confidence must be between 1 and 5")
        @Max(value = 5, message = "Confidence must be between 1 and 5")
        Integer confidence,

        Boolean practiced) {
}
