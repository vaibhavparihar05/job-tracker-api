package com.vaibhav.jobtracker.application;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {

    Optional<JobApplication> findByIdAndOwnerId(Long id, Long ownerId);

    @Query("""
            SELECT j FROM JobApplication j
            WHERE j.owner.id = :ownerId
              AND (:status IS NULL OR j.status = :status)
              AND (:search IS NULL
                   OR LOWER(j.company) LIKE LOWER(CONCAT('%', :search, '%'))
                   OR LOWER(j.role) LIKE LOWER(CONCAT('%', :search, '%')))
            """)
    Page<JobApplication> searchByOwner(
            @Param("ownerId") Long ownerId,
            @Param("status") ApplicationStatus status,
            @Param("search") String search,
            Pageable pageable);

    List<JobApplication> findByOwnerIdOrderByAppliedDateDescIdDesc(Long ownerId);

    long countByOwnerId(Long ownerId);

    long countByOwnerIdAndStatus(Long ownerId, ApplicationStatus status);

    @Query("""
            SELECT COUNT(j) FROM JobApplication j
            WHERE j.owner.id = :ownerId
              AND j.followUpDate IS NOT NULL
              AND j.followUpDate <= :today
              AND j.status NOT IN :closedStatuses
            """)
    long countFollowUpsDue(
            @Param("ownerId") Long ownerId,
            @Param("today") LocalDate today,
            @Param("closedStatuses") Collection<ApplicationStatus> closedStatuses);
}
