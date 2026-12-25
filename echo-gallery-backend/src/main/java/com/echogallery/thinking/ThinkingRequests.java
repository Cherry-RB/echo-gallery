package com.echogallery.thinking;

import java.util.UUID;

import com.echogallery.material.MaterialLinkInput;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class ThinkingRequests {
    private ThinkingRequests() {}

    public record DomainSave(@NotNull String name, String description, String desiredChange,
            String themeColor, Long expectedVersion) {}
    public record Create(@NotNull String title, Long domainId, String description, String currentFocus,
            String nextStep, String conclusion, @NotNull UUID requestId) {}
    public record Content(@NotNull String text, @NotNull @Min(0) Long expectedContentVersion) {}
    public record Append(@NotNull String text, @NotNull UUID requestId,
            @NotNull @Min(0) Long expectedContentVersion) {}
    public record Counter(@NotNull @Min(0) @Max(ThinkingText.MAX_COUNT) Long value,
            @NotNull @Min(0) Long expectedCounterVersion) {}
    public record MaterialSave(@NotNull @Valid MaterialLinkInput material,
            @NotNull @Min(0) Long expectedMaterialsVersion) {}
}
