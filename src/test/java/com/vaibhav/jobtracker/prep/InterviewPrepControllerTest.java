package com.vaibhav.jobtracker.prep;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.vaibhav.jobtracker.common.ResourceNotFoundException;
import com.vaibhav.jobtracker.config.SecurityConfig;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionRequest;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionResponse;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemResponse;
import com.vaibhav.jobtracker.prep.dto.PrepSummaryResponse;
import com.vaibhav.jobtracker.security.AppUserDetailsService;
import com.vaibhav.jobtracker.security.JwtService;
import java.time.Instant;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(InterviewPrepController.class)
@Import(SecurityConfig.class)
class InterviewPrepControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private InterviewPrepService prepService;

    @MockBean
    private JwtService jwtService;

    @MockBean
    private AppUserDetailsService userDetailsService;

    @Test
    void unauthenticatedPrepRequestIsRejected() throws Exception {
        mockMvc.perform(get("/api/applications/10/prep"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void summaryReturnsQuestionsChecklistAndProgress() throws Exception {
        Map<QuestionCategory, Long> byCategory = new EnumMap<>(QuestionCategory.class);
        byCategory.put(QuestionCategory.TECHNICAL, 1L);
        byCategory.put(QuestionCategory.BEHAVIORAL, 0L);
        byCategory.put(QuestionCategory.COMPANY, 0L);
        when(prepService.summary("vaibhav@example.com", 10L)).thenReturn(
                new PrepSummaryResponse(
                        10L, "Acme", "Java Developer",
                        List.of(new InterviewQuestionResponse(
                                1L, 10L, QuestionCategory.TECHNICAL, "Explain JPA",
                                null, 4, true, Instant.now(), Instant.now())),
                        byCategory, 1, 4.0,
                        List.of(new PrepChecklistItemResponse(
                                2L, 10L, "Research", true, 0, Instant.now(), Instant.now())),
                        1, 1, "note"));

        mockMvc.perform(get("/api/applications/10/prep"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Acme"))
                .andExpect(jsonPath("$.questions[0].category").value("TECHNICAL"))
                .andExpect(jsonPath("$.averageConfidence").value(4.0))
                .andExpect(jsonPath("$.checklistDone").value(1));
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void createQuestionReturns201AndValidationRejectsBlankAndBadConfidence() throws Exception {
        when(prepService.createQuestion(
                eq("vaibhav@example.com"), eq(10L), any(InterviewQuestionRequest.class)))
                .thenReturn(new InterviewQuestionResponse(
                        1L, 10L, QuestionCategory.BEHAVIORAL, "Tell me about a conflict",
                        null, null, false, Instant.now(), Instant.now()));

        mockMvc.perform(post("/api/applications/10/prep/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"category": "BEHAVIORAL", "question": "Tell me about a conflict"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.category").value("BEHAVIORAL"));

        mockMvc.perform(post("/api/applications/10/prep/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question": "   ", "confidence": 9}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.question").exists())
                .andExpect(jsonPath("$.fieldErrors.confidence").exists());
    }

    @Test
    @WithMockUser(username = "vaibhav@example.com")
    void toggleAndDeleteAndMissingApplication() throws Exception {
        when(prepService.toggleChecklistItem("vaibhav@example.com", 10L, 2L))
                .thenReturn(new PrepChecklistItemResponse(
                        2L, 10L, "Research", true, 0, Instant.now(), Instant.now()));
        mockMvc.perform(patch("/api/applications/10/prep/checklist/2/toggle"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.done").value(true));

        mockMvc.perform(delete("/api/applications/10/prep/questions/1"))
                .andExpect(status().isNoContent());

        when(prepService.summary("vaibhav@example.com", 99L))
                .thenThrow(new ResourceNotFoundException("Job application 99 not found"));
        mockMvc.perform(get("/api/applications/99/prep"))
                .andExpect(status().isNotFound());
    }
}
