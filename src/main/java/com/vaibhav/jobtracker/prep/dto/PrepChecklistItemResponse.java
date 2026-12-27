package com.vaibhav.jobtracker.prep.dto;

import com.vaibhav.jobtracker.prep.PrepChecklistItem;
import java.time.Instant;

public record PrepChecklistItemResponse(
        Long id,
        Long applicationId,
        String label,
        boolean done,
        int sortOrder,
        Instant createdAt,
        Instant updatedAt) {

    public static PrepChecklistItemResponse from(PrepChecklistItem item) {
        return new PrepChecklistItemResponse(
                item.getId(),
                item.getApplication().getId(),
                item.getLabel(),
                item.isDone(),
                item.getSortOrder(),
                item.getCreatedAt(),
                item.getUpdatedAt());
    }
}
