package com.echogallery.overview;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.List;
import com.echogallery.thinking.*;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OverviewService {
    private final ThinkingIssueRepository issues;
    private final ThinkingMaterialRepository materials;
    private final ThinkingAppendRequestRepository appends;
    private final com.echogallery.treasure.TreasureService treasureService;
    private final com.echogallery.work.CreativeWorkRepository works;
    private final Clock clock;

    public OverviewResponse.OverviewCurrentResponse getCurrentOverview() {
        Long owner = SecurityUtil.getCurrentUserId();
        Specification<ThinkingIssue> spec = (root, query, cb) -> {
            var domain = root.join("domain", jakarta.persistence.criteria.JoinType.LEFT);
            return cb.and(
                cb.equal(root.get("user").get("id"), owner),
                cb.or(cb.isNull(domain.get("id")), cb.isFalse(domain.get("archived"))),
                root.get("status").in(ThinkingStatus.INCUBATING, ThinkingStatus.THINKING, ThinkingStatus.TRYING));
        };
        var page = issues.findSummaries(spec, PageRequest.of(0, 6, Sort.by(Sort.Direction.DESC, "updatedAt", "id")));
        return new OverviewResponse.OverviewCurrentResponse(page.getTotalElements(), treasureService.activeCount(),
                works.countByUserIdAndArchivedFalse(owner),
                page.getContent(), treasureService.actions());
    }

    public OverviewRecentResponse getRecentOverview(int periodDays) {
        if (!List.of(7, 30, 90).contains(periodDays)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "期間只支援 7、30 或 90 天");
        }
        var end = ZonedDateTime.now(clock);
        var start = end.minusDays(periodDays);
        Long owner = SecurityUtil.getCurrentUserId();
        var growth = treasureService.growth(start, end);
        var activity = treasureService.recentActivity(start, end);
        var recent = materials.findByIssueUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(owner, start, end);
        var counts = List.of(
                new OverviewResponse.ActivityResponse("thinking-material", recent.size()),
                new OverviewResponse.ActivityResponse("thinking-record", appends.countByIssueUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(owner, start, end)),
                new OverviewResponse.ActivityResponse("treasure-collected", growth.collectedCount()),
                new OverviewResponse.ActivityResponse("treasure-promoted", growth.promotedTreasureCount()),
                new OverviewResponse.ActivityResponse("treasure-yield", growth.yieldRecordCount()));
        var previews = recent.stream().limit(12).map(m -> new OverviewResponse.ThinkingMaterialResponse(
                m.getId(), m.getIssue().getId(), m.getUrl(), m.getLabel(), m.getNote(),
                m.getCreatedAt(), m.getIssue().getTitle())).toList();
        return new OverviewRecentResponse(periodDays, start, end, new OverviewResponse.OverviewPeriodResponse(
                growth, activity.yields(), activity.progress(), counts, previews));
    }
}
