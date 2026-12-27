package com.vaibhav.jobtracker.prep;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {

    /** One application's questions, oldest first (stable bank order). */
    List<InterviewQuestion> findByApplicationIdOrderByCreatedAtAscIdAsc(Long applicationId);

    /** Scoped lookup so another user's question id looks missing (404). */
    Optional<InterviewQuestion> findByIdAndApplicationId(Long id, Long applicationId);
}
