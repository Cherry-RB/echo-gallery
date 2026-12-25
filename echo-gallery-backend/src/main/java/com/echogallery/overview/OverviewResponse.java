package com.echogallery.overview;

import java.time.ZonedDateTime;
import java.util.List;
import com.echogallery.thinking.ThinkingResponses;

public final class OverviewResponse {
    private OverviewResponse() {}
    public record OverviewCurrentResponse(long activeIssueCount, long treasureCount, long workCount,
            List<ThinkingResponses.Issue> thinkingIssues,
            List<com.echogallery.treasure.TreasureResponses.Summary> treasureActions) {}
    public record OverviewPeriodResponse(
            com.echogallery.treasure.TreasureResponses.Growth treasureGrowth,
            List<com.echogallery.treasure.TreasureResponses.Event> recentTreasureYields,
            List<com.echogallery.treasure.TreasureResponses.Event> recentTreasureProgress,
            List<ActivityResponse> activities, List<ThinkingMaterialResponse> recentThinkingMaterials) {}
    public record ActivityResponse(String key, long value) {}
    public record ThinkingMaterialResponse(Long id, Long issueId, String url, String label, String note,
            ZonedDateTime addedAt, String issueTitle) {}
}
