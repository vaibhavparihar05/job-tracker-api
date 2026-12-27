package com.vaibhav.jobtracker.prep;

import com.vaibhav.jobtracker.application.JobApplication;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One interview-prep question attached to a job application, with the
 * owner's own answer notes and a self-rated confidence (1-5, nullable
 * until rated). Deleting the application removes its questions via the
 * FK cascade in Flyway V4.
 */
@Entity
@Table(name = "interview_questions")
public class InterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private JobApplication application;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private QuestionCategory category = QuestionCategory.TECHNICAL;

    @Column(nullable = false, length = 500)
    private String question;

    @Column(name = "answer_notes", columnDefinition = "TEXT")
    private String answerNotes;

    /** Self-rated confidence 1 (shaky) to 5 (solid); null until rated. */
    @Column
    private Integer confidence;

    @Column(nullable = false)
    private boolean practiced;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected InterviewQuestion() {
    }

    public InterviewQuestion(JobApplication application) {
        this.application = application;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public JobApplication getApplication() { return application; }
    public QuestionCategory getCategory() { return category; }
    public void setCategory(QuestionCategory category) { this.category = category; }
    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }
    public String getAnswerNotes() { return answerNotes; }
    public void setAnswerNotes(String answerNotes) { this.answerNotes = answerNotes; }
    public Integer getConfidence() { return confidence; }
    public void setConfidence(Integer confidence) { this.confidence = confidence; }
    public boolean isPracticed() { return practiced; }
    public void setPracticed(boolean practiced) { this.practiced = practiced; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
