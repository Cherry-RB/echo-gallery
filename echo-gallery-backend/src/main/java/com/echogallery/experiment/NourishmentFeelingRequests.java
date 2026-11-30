package com.echogallery.experiment;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class NourishmentFeelingRequests {
    private NourishmentFeelingRequests() {
    }

    public record Upsert(
            @NotBlank @Size(max = 100) String name,
            @Size(max = 1000) String description,
            @NotNull NourishmentFeelingColor colorKey) {
    }

    public record Order(@NotEmpty List<@NotNull Long> feelingIds) {
    }
}
