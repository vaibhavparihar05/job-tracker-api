package com.vaibhav.jobtracker.application;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationStatusHistoryRepository
        extends JpaRepository<ApplicationStatusHistory, Long> {

    /** One application's transitions, oldest first (id breaks same-instant ties). */
    List<ApplicationStatusHistory> findByApplicationIdOrderByChangedAtAscIdAsc(Long applicationId);

    /** Every transition for the owner's applications, for the analytics funnel. */
    @Query("""
            SELECT h FROM ApplicationStatusHistory h
            WHERE h.application.owner.id = :ownerId
            ORDER BY h.changedAt ASC, h.id ASC
            """)
    List<ApplicationStatusHistory> findByOwnerId(@Param("ownerId") Long ownerId);
}
