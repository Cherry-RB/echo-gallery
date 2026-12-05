package com.echogallery.experiment;

import java.time.ZonedDateTime;

public record ExperimentTaskResponse(
        Long id,
        ExperimentSummary experiment,
        FeelingSummary nourishmentFeeling,
        String title,
        String description,
        ExperimentFeelingDirection feelingDirection,
        ExperimentTaskStatus status,
        int positiveCount,
        int neutralCount,
        int negativeCount,
        long recordCount,
        long version,
        ZonedDateTime createdAt,
        ZonedDateTime updatedAt) {

    public record ExperimentSummary(Long id, String title, boolean archived) {
    }

    public record FeelingSummary(
            Long id, String name, NourishmentFeelingColor colorKey, boolean archived) {
    }

    static ExperimentTaskResponse from(ExperimentTaskCard task, long recordCount) {
        return new ExperimentTaskResponse(
                task.getId(),
                new ExperimentSummary(task.getExperiment().getId(), task.getExperiment().getTitle(),
                        task.getExperiment().isArchived()),
                task.getNourishmentFeeling() == null ? null : new FeelingSummary(
                        task.getNourishmentFeeling().getId(), task.getNourishmentFeeling().getName(),
                        task.getNourishmentFeeling().getColorKey(), task.getNourishmentFeeling().isArchived()),
                task.getTitle(), task.getDescription(), task.getFeelingDirection(), task.getStatus(), task.getPositiveCount(),
                task.getNeutralCount(), task.getNegativeCount(), recordCount, task.getVersion(),
                task.getCreatedAt(), task.getUpdatedAt());
    }
}
