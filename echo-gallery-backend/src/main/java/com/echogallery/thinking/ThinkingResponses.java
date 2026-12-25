package com.echogallery.thinking;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

public final class ThinkingResponses {
    private ThinkingResponses() {}

    public record Domain(Long id, String name, String description, String desiredChange,
            String themeColor, long version, ZonedDateTime createdAt, ZonedDateTime updatedAt,
            boolean archived, int displayOrder) {}
    public record DomainRef(Long id, String name) {}
    public record Issue(Long id, String title, String description, String currentFocus, String nextStep,
            String conclusion, ThinkingStatus status, DomainRef domain, String latestPreview, String latestText,
            ZonedDateTime latestCreatedAt, ZonedDateTime latestEditedAt, boolean hasHistory,
            long recordCount, long infoVersion, long contentVersion, long counterVersion,
            long materialsVersion, long rowVersion, ZonedDateTime createdAt, ZonedDateTime updatedAt) {}
    public record Content(String historyText, String latestText, ZonedDateTime latestCreatedAt,
            ZonedDateTime latestEditedAt, long contentVersion, long rowVersion) {}
    public record Appended(UUID requestId, boolean replayed, Issue issue) {}
    public record Material(Long id, String url, String label, String note,
            ZonedDateTime createdAt, ZonedDateTime updatedAt) {}
    public record Materials(long version, List<Material> items) {}
    public record Work(Long workId, String title, boolean archived) {}
}
