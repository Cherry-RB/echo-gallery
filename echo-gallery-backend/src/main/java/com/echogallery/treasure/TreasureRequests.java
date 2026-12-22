package com.echogallery.treasure;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;
import jakarta.validation.constraints.*;
import jakarta.validation.Valid;
import com.echogallery.material.MaterialLinkInput;

public final class TreasureRequests {
    private TreasureRequests() {}

    public record Content(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 50000) String description,
            @Size(max = 2048) String artifactUrl,
            @Size(max = 2048) String coverImageUrl,
            @NotNull LocalDate acquiredOn,
            @Size(max = 20) List<@NotNull @Valid Material> materials,
            @Positive Long sourceExperimentId,
            @Size(max = 20) List<@NotNull @Positive Long> sourceTreasureIds) implements com.echogallery.common.RejectRetiredCardFields {}

    public record Basic(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 50000) String description,
            @Size(max = 2048) String artifactUrl,
            @Size(max = 2048) String coverImageUrl,
            @NotNull LocalDate acquiredOn) {}

    public record Sources(
            @NotNull @Size(max = 20) List<@NotNull @Valid Material> materials,
            @Positive Long sourceExperimentId,
            @NotNull @Size(max = 20) List<@NotNull @Positive Long> sourceTreasureIds,
            @NotNull @Min(0) Long expectedSourcesVersion) implements com.echogallery.common.RejectRetiredCardFields {}

    public record Material(Long id, @Size(max = 2048) String url,
            @Size(max = 255) String label, @Size(max = 2000) String note) implements com.echogallery.common.RejectRetiredCardFields {
        public MaterialLinkInput value() { return new MaterialLinkInput(url, label, note); }
    }

    public record Trial(
            TreasureRank targetRank,
            @NotBlank @Size(max = 255) String title,
            @NotBlank @Size(max = 50000) String criteria) implements com.echogallery.common.RejectRetiredCardFields {}

    public record Result(
            @NotBlank @Size(max = 50000) String resultNote,
            @Size(max = 2048) String evidenceUrl,
            @NotNull ZonedDateTime attemptedAt) {}

    public record Attempt(
            @NotNull TrialStatus status,
            @NotBlank @Size(max = 50000) String resultNote,
            @Size(max = 2048) String evidenceUrl,
            @NotNull ZonedDateTime attemptedAt) {}

    public record Yield(
            @NotBlank @Size(max = 255) String title,
            @Size(max = 50000) String description,
            @NotNull LocalDate occurredOn,
            @Valid MaterialLinkInput material,
            @Min(0) Long expectedVersion) implements com.echogallery.common.RejectRetiredCardFields {}
}
