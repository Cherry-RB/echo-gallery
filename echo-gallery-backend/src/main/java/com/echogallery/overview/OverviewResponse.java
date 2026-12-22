package com.echogallery.overview;

import java.time.ZonedDateTime;
import java.util.List;

public record OverviewResponse(
        int periodDays,
        ZonedDateTime periodStartAt,
        ZonedDateTime periodEndAt,
        OverviewCurrentResponse current,
        OverviewPeriodResponse period) {

    public record OverviewCurrentResponse(
            int activeExperimentCount,
            long treasureCount,
            long workCount,
            List<ExperimentTryResponse> experimentTries,
            List<com.echogallery.treasure.TreasureResponses.Summary> treasureActions) {
    }

    public record OverviewPeriodResponse(
            com.echogallery.treasure.TreasureResponses.Growth treasureGrowth,
            List<com.echogallery.treasure.TreasureResponses.Event> recentTreasureYields,
            List<com.echogallery.treasure.TreasureResponses.Event> recentTreasureProgress,
            List<ActivityResponse> activities,
            List<ExperimentMaterialResponse> recentExperimentMaterials) {
    }


    public record ActivityResponse(String key, int value) {
    }

    public record ExperimentMaterialResponse(Long id, Long recordId, String url, String label, String note,
            ZonedDateTime addedAt, Long experimentId, String experimentTitle) {}

    public record ExperimentTryResponse(Long experimentId, String experimentTitle, String summary, long explorationRecordCount) {
    }

}
