package com.echogallery.work;

import java.time.LocalDate;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class WorkRequests {
    private WorkRequests() {}
    public record Info(@NotBlank @Size(max = 255) String title,
            @Size(max = 50000) String description, Long experimentId,
            @NotNull CreativeWork.Mode editorMode, @Size(max = 2048) String externalUrl,
            @Size(max = 100) List<@NotNull @Valid Source> sources) implements com.echogallery.common.RejectRetiredCardFields {}
    public record Body(@NotNull String body, @NotNull @Min(0) Long expectedVersion) {}
    public record Stage(@NotNull CreativeWork.Stage stage, LocalDate firstCompletedOn) {}
    public record NextStep(@Size(max = 50000) String nextStep) {}
    public record Share(boolean published, @Size(max = 2048) String shareUrl,
            LocalDate sharedOn, @Size(max = 50000) String shareNote) {}
    public record Source(@NotNull WorkSource.Kind kind, @Valid com.echogallery.material.MaterialLinkInput material, Long recordId) implements com.echogallery.common.RejectRetiredCardFields {}
    public record Sources(@NotNull @Min(0) Long expectedVersion,
            @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Source> sources) implements com.echogallery.common.RejectRetiredCardFields {}
    public record Material(@NotNull @Min(0) Long expectedVersion,
            @NotNull @Valid com.echogallery.material.MaterialLinkInput material) implements com.echogallery.common.RejectRetiredCardFields {}
    public record Link(@NotNull @Positive Long treasureId) {}
    public record TreasureWorks(@NotNull @Size(max = 100) List<@NotNull @Positive Long> workIds,
            @NotNull @Size(max = 100) List<@NotNull @Positive Long> expectedWorkIds) {}
}
