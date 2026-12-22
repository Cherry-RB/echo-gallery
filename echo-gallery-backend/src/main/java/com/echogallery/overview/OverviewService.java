package com.echogallery.overview;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.experiment.Experiment;
import com.echogallery.experiment.ExperimentRecord;
import com.echogallery.experiment.ExperimentRecordRepository;
import com.echogallery.experiment.ExperimentRepository;
import com.echogallery.experiment.ExperimentRecordReferenceRepository;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OverviewService {

    private static final List<Integer> ALLOWED_PERIOD_DAYS = List.of(7, 30, 90);
    private static final int EXPERIMENT_TRY_LIMIT = 9;
    private static final int EXPERIMENT_MATERIAL_LIMIT = 12;
    private final ExperimentRepository experimentRepository;
    private final ExperimentRecordRepository experimentRecordRepository;
    private final ExperimentRecordReferenceRepository experimentRecordReferenceRepository;
    private final com.echogallery.treasure.TreasureService treasureService;
    private final com.echogallery.work.CreativeWorkRepository workRepository;
    private final Clock clock;

    @Transactional(readOnly = true)
    public OverviewResponse.OverviewCurrentResponse getCurrentOverview() {
        return buildCurrentOverview(SecurityUtil.getCurrentUserId(), ZonedDateTime.now(clock));
    }

    @Transactional(readOnly = true)
    public OverviewRecentResponse getRecentOverview(int periodDays) {
        validatePeriodDays(periodDays);
        Long userId = SecurityUtil.getCurrentUserId();
        ZonedDateTime periodEndAt = ZonedDateTime.now(clock);
        ZonedDateTime periodStartAt = periodEndAt.minusDays(periodDays);
        return new OverviewRecentResponse(
                periodDays,
                periodStartAt,
                periodEndAt,
                buildPeriodOverview(userId, periodStartAt, periodEndAt));
    }

    private OverviewResponse.OverviewCurrentResponse buildCurrentOverview(Long userId, ZonedDateTime now) {

        List<Experiment> activeExperiments = experimentRepository
                .findByUserIdAndIsArchivedFalseOrderByUpdatedAtDescIdDesc(userId, PageRequest.of(0, EXPERIMENT_TRY_LIMIT));
        Map<Long, ExperimentRecord> latestRecords = activeExperiments.isEmpty()
                ? Map.of()
                : experimentRecordRepository.findByExperimentIdInOrderByRecordedOnDescIdDesc(
                        activeExperiments.stream().map(Experiment::getId).toList()).stream()
                        .collect(Collectors.toMap(record -> record.getExperiment().getId(), record -> record, (first, ignored) -> first));
        Map<Long, Long> explorationRecordCounts = activeExperiments.isEmpty()
                ? Map.of()
                : experimentRecordRepository.countByExperimentIds(
                        activeExperiments.stream().map(Experiment::getId).toList())
                        .stream()
                        .collect(Collectors.toMap(
                                ExperimentRecordRepository.RecordCount::getExperimentId,
                                ExperimentRecordRepository.RecordCount::getRecordCount));
        List<OverviewResponse.ExperimentTryResponse> experimentTries = activeExperiments.stream()
                .map(experiment -> toExperimentTry(experiment, latestRecords.get(experiment.getId()),
                        explorationRecordCounts.getOrDefault(experiment.getId(), 0L)))
                .toList();

        return new OverviewResponse.OverviewCurrentResponse(
                safeInt(experimentRepository.countByUserIdAndIsArchivedFalse(userId)),
                treasureService.activeCount(), workRepository.countByUserIdAndArchivedFalse(userId),
                experimentTries, treasureService.actions());
    }

    private OverviewResponse.OverviewPeriodResponse buildPeriodOverview(
            Long userId,
            ZonedDateTime periodStartAt,
            ZonedDateTime periodEndAt) {
        var growth = treasureService.growth(periodStartAt, periodEndAt);
        var treasureActivity = treasureService.recentActivity(periodStartAt, periodEndAt);
        return new OverviewResponse.OverviewPeriodResponse(
                growth,
                treasureActivity.yields(),
                treasureActivity.progress(),
                buildActivities(userId, periodStartAt, periodEndAt, growth),
                findRecentExperimentMaterials(userId, periodStartAt, periodEndAt));
    }

    private List<OverviewResponse.ActivityResponse> buildActivities(
            Long userId,
            ZonedDateTime periodStartAt,
            ZonedDateTime periodEndAt,
            com.echogallery.treasure.TreasureResponses.Growth growth) {
        return List.of(
                activity("experiment-material", recentExperimentMaterials(userId, periodStartAt, periodEndAt).size()),
                activity("exploration-record", experimentRecordRepository
                        .countByExperimentUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(userId, periodStartAt, periodEndAt)),
                activity("treasure-collected", growth.collectedCount()),
                activity("treasure-promoted", growth.promotedTreasureCount()),
                activity("treasure-yield", growth.yieldRecordCount()));
    }

    private List<OverviewResponse.ExperimentMaterialResponse> findRecentExperimentMaterials(
            Long userId,
            ZonedDateTime periodStartAt,
            ZonedDateTime periodEndAt) {
        var materials = recentExperimentMaterials(userId, periodStartAt, periodEndAt);
        return materials.stream().limit(EXPERIMENT_MATERIAL_LIMIT)
                .map(this::toExperimentMaterial)
                .toList();
    }

    private List<com.echogallery.experiment.ExperimentRecordReference> recentExperimentMaterials(Long userId, ZonedDateTime start, ZonedDateTime end) {
        return experimentRecordReferenceRepository.findRecentReferences(userId, start, end);
    }

    private OverviewResponse.ExperimentMaterialResponse toExperimentMaterial(com.echogallery.experiment.ExperimentRecordReference material) {
        var record = material.getRecord();
        var experiment = record.getExperiment();
        return new OverviewResponse.ExperimentMaterialResponse(material.getId(), record.getId(), material.getUrl(),
                material.getLabel(), material.getNote(), material.getCreatedAt(), experiment.getId(), experiment.getTitle());
    }
    private OverviewResponse.ExperimentTryResponse toExperimentTry(
            Experiment experiment,
            ExperimentRecord latestRecord,
            long explorationRecordCount) {
        String summary = latestRecord == null ? "" : java.util.stream.Stream.of(
                latestRecord.getContent(), latestRecord.getTitle())
                .filter(value -> value != null && !value.isBlank()).findFirst().orElse("");
        return new OverviewResponse.ExperimentTryResponse(
                experiment.getId(),
                experiment.getTitle(),
                summary,
                explorationRecordCount);
    }

    private OverviewResponse.ActivityResponse activity(String key, long count) {
        return new OverviewResponse.ActivityResponse(key, safeInt(count));
    }

    private void validatePeriodDays(int periodDays) {
        if (!ALLOWED_PERIOD_DAYS.contains(periodDays)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "期間只支援 7、30 或 90 天");
        }
    }

    private int safeInt(long value) {
        return Math.toIntExact(value);
    }

}
