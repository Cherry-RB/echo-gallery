package com.echogallery.experiment;

import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class ExperimentTemplateRequests {
    private ExperimentTemplateRequests() {}
    public record Preset(Long linkedTaskCardId, @NotNull @Size(max = 50) List<@NotNull Long> topicIds,
            @Size(max = 255) String title, @Size(max = 10000) String content,
            boolean understandingNode, boolean methodCandidate, ExperimentRecordDraft.Highlight highlight,
            @NotNull @Size(max = 50) List<@NotNull @Valid ExperimentRecordReferenceRequest> references) {}
    public record Save(@NotNull Long experimentId, @NotBlank @Size(max = 2000) String method,
            @NotNull @Valid Preset preset, Long expectedVersion) {}
    public record State(@NotNull Boolean value, @NotNull Long expectedVersion) {}
}
