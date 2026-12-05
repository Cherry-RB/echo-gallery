package com.echogallery.experiment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ExperimentTaskRequests {
    private ExperimentTaskRequests() {
    }

    public record Create(
            @NotNull Long experimentId,
            Long nourishmentFeelingId,
            @NotBlank @Size(max = 255) String title,
            @Size(max = 10000) String description,
            ExperimentFeelingDirection feelingDirection) {
    }

    public record Update(
            Long nourishmentFeelingId,
            @NotBlank @Size(max = 255) String title,
            @Size(max = 10000) String description,
            ExperimentFeelingDirection feelingDirection,
            @NotNull Long expectedVersion) {
    }

    public record Status(
            @NotNull ExperimentTaskStatus status,
            @NotNull Long expectedVersion) {
    }

    public record Feedback(
            @NotNull ExperimentTaskOutcome outcome,
            ExperimentTaskOutcome previousOutcome,
            Long expectedVersion) {
    }

    public record UndoFeedback(
            @NotNull ExperimentTaskOutcome outcome,
            @NotNull Long expectedVersion) {
    }
}
