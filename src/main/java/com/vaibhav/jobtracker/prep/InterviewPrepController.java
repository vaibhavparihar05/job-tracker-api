package com.vaibhav.jobtracker.prep;

import com.vaibhav.jobtracker.prep.dto.InterviewQuestionRequest;
import com.vaibhav.jobtracker.prep.dto.InterviewQuestionResponse;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemRequest;
import com.vaibhav.jobtracker.prep.dto.PrepChecklistItemResponse;
import com.vaibhav.jobtracker.prep.dto.PrepSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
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
import org.springframework.web.bind.annotation.RestController;

/** Interview prep (question bank + checklist) nested under one application. */
@RestController
@RequestMapping("/api/applications/{applicationId}/prep")
@Tag(name = "Interview prep", description = "Question bank and checklist per application")
public class InterviewPrepController {

    private final InterviewPrepService prepService;

    public InterviewPrepController(InterviewPrepService prepService) {
        this.prepService = prepService;
    }

    @GetMapping
    @Operation(summary = "Prep summary: questions, checklist and progress for one application")
    public PrepSummaryResponse summary(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long applicationId) {
        return prepService.summary(user.getUsername(), applicationId);
    }

    @PostMapping("/questions")
    @Operation(summary = "Add an interview question to the bank")
    public ResponseEntity<InterviewQuestionResponse> createQuestion(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @Valid @RequestBody InterviewQuestionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(prepService.createQuestion(user.getUsername(), applicationId, request));
    }

    @PutMapping("/questions/{questionId}")
    @Operation(summary = "Replace an interview question (category, notes, confidence, practiced)")
    public InterviewQuestionResponse updateQuestion(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @PathVariable Long questionId,
            @Valid @RequestBody InterviewQuestionRequest request) {
        return prepService.updateQuestion(user.getUsername(), applicationId, questionId, request);
    }

    @DeleteMapping("/questions/{questionId}")
    @Operation(summary = "Delete an interview question")
    public ResponseEntity<Void> deleteQuestion(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @PathVariable Long questionId) {
        prepService.deleteQuestion(user.getUsername(), applicationId, questionId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/checklist")
    @Operation(summary = "Add a prep checklist item")
    public ResponseEntity<PrepChecklistItemResponse> createChecklistItem(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @Valid @RequestBody PrepChecklistItemRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(prepService.createChecklistItem(user.getUsername(), applicationId, request));
    }

    @PutMapping("/checklist/{itemId}")
    @Operation(summary = "Rename a checklist item and/or set its done flag")
    public PrepChecklistItemResponse updateChecklistItem(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @PathVariable Long itemId,
            @Valid @RequestBody PrepChecklistItemRequest request) {
        return prepService.updateChecklistItem(user.getUsername(), applicationId, itemId, request);
    }

    @PatchMapping("/checklist/{itemId}/toggle")
    @Operation(summary = "Toggle a checklist item done / not done")
    public PrepChecklistItemResponse toggleChecklistItem(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @PathVariable Long itemId) {
        return prepService.toggleChecklistItem(user.getUsername(), applicationId, itemId);
    }

    @DeleteMapping("/checklist/{itemId}")
    @Operation(summary = "Delete a checklist item")
    public ResponseEntity<Void> deleteChecklistItem(
            @AuthenticationPrincipal UserDetails user,
            @PathVariable Long applicationId,
            @PathVariable Long itemId) {
        prepService.deleteChecklistItem(user.getUsername(), applicationId, itemId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/checklist/defaults")
    @Operation(summary = "Seed the standard prep checklist (idempotent, no duplicates)")
    public List<PrepChecklistItemResponse> seedDefaultChecklist(
            @AuthenticationPrincipal UserDetails user, @PathVariable Long applicationId) {
        return prepService.seedDefaultChecklist(user.getUsername(), applicationId);
    }
}
