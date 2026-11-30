package com.echogallery.experiment;

import java.time.ZonedDateTime;

public record NourishmentFeelingResponse(
        Long id,
        String name,
        String description,
        NourishmentFeelingColor colorKey,
        int displayOrder,
        boolean archived,
        long taskCount,
        ZonedDateTime createdAt,
        ZonedDateTime updatedAt) {

    static NourishmentFeelingResponse from(NourishmentFeeling feeling, long taskCount) {
        return new NourishmentFeelingResponse(
                feeling.getId(), feeling.getName(), feeling.getDescription(), feeling.getColorKey(),
                feeling.getDisplayOrder(), feeling.isArchived(), taskCount,
                feeling.getCreatedAt(), feeling.getUpdatedAt());
    }
}
