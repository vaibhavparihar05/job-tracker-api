package com.vaibhav.jobtracker.prep;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrepChecklistItemRepository extends JpaRepository<PrepChecklistItem, Long> {

    List<PrepChecklistItem> findByApplicationIdOrderBySortOrderAscIdAsc(Long applicationId);

    Optional<PrepChecklistItem> findByIdAndApplicationId(Long id, Long applicationId);
}
