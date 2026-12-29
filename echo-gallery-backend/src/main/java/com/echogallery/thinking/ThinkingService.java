package com.echogallery.thinking;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

import com.echogallery.common.PageResponse;
import com.echogallery.material.MaterialLinkValidator;
import com.echogallery.user.UserLockService;
import com.echogallery.util.SecurityUtil;
import com.echogallery.work.CreativeWorkRepository;
import com.echogallery.work.WorkSourceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static com.echogallery.thinking.ThinkingText.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ThinkingService {
    private final ThinkingDomainRepository domains;
    private final ThinkingIssueRepository issues;
    private final ThinkingMaterialRepository materials;
    private final ThinkingAppendRequestRepository appends;
    private final UserLockService locks;
    private final CreativeWorkRepository works;
    private final WorkSourceRepository sources;
    private final ObjectMapper json;
    private final Clock clock;
    private static final Set<String> COLORS = Set.of("LEAF", "LAKE", "AMBER", "LAVENDER", "CORAL", "MIST");

    public List<ThinkingResponses.Domain> domains() {
        return domains.findByUserIdOrderByDisplayOrderAscIdAsc(owner()).stream().map(this::domainView).toList();
    }

    @Transactional
    public ThinkingResponses.Domain createDomain(ThinkingRequests.DomainSave request) {
        var domain = new ThinkingDomain();
        domain.setUser(locks.lockOwner(owner()));
        domain.setDisplayOrder(domains.findByUserIdOrderByDisplayOrderAscIdAsc(owner()).stream()
                .mapToInt(ThinkingDomain::getDisplayOrder).max().orElse(0) + 1);
        domain.setCreatedAt(now());
        applyDomain(domain, request);
        return domainView(domains.saveAndFlush(domain));
    }

    @Transactional
    public ThinkingResponses.Domain updateDomain(Long id, ThinkingRequests.DomainSave request) {
        lock();
        var domain = domain(id);
        version(domain.getVersion(), request.expectedVersion());
        applyDomain(domain, request);
        domains.flush();
        return domainView(domain);
    }

    @Transactional
    public void deleteDomain(Long id, long expectedVersion) {
        lock();
        var domain = domain(id);
        version(domain.getVersion(), expectedVersion);
        for (var issue : issues.findByDomainIdAndUserId(id, owner())) {
            issue.setDomain(null);
            issue.setInfoVersion(issue.getInfoVersion() + 1);
            touch(issue);
        }
        for (var work : works.findByDomainIdAndUserId(id, owner())) work.setDomain(null);
        issues.flush();
        works.flush();
        domains.delete(domain);
        domains.flush();
    }

    @Transactional
    public ThinkingResponses.Domain archiveDomain(Long id, ThinkingRequests.DomainArchive request) {
        lock();
        var domain = domain(id);
        version(domain.getVersion(), request.expectedVersion());
        domain.setArchived(request.archived());
        domain.setUpdatedAt(now());
        domains.flush();
        return domainView(domain);
    }

    @Transactional
    public List<ThinkingResponses.Domain> orderDomains(ThinkingRequests.DomainOrder request) {
        lock();
        var current = domains.findByUserIdOrderByDisplayOrderAscIdAsc(owner());
        var byId = current.stream().collect(Collectors.toMap(ThinkingDomain::getId, d -> d));
        var ids = request.domains().stream().map(ThinkingRequests.DomainPosition::id).toList();
        if (ids.size() != current.size() || new HashSet<>(ids).size() != ids.size() || !byId.keySet().equals(new HashSet<>(ids))) {
            throw conflict("領域清單已變更，請重新載入後排序");
        }
        for (var position : request.domains()) version(byId.get(position.id()).getVersion(), position.expectedVersion());
        for (int index = 0; index < request.domains().size(); index++) byId.get(ids.get(index)).setDisplayOrder(index + 1);
        domains.flush();
        return domains();
    }

    public PageResponse<ThinkingResponses.Issue> list(String keyword, Long domainId, boolean unclassified, boolean archivedDomains,
            String status, String sort, int page, int size) {
        if (domainId != null && unclassified) throw bad("領域與未分類不可同時選擇");
        if (unclassified && archivedDomains) throw bad("已封存領域與未分類不可同時選擇");
        if (domainId != null) domain(domainId);
        boolean actionable = "ACTIVE".equals(status);
        ThinkingStatus selected = status == null || status.isBlank() || "ALL".equals(status) || actionable ? null : status(status);
        Specification<ThinkingIssue> spec = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("user").get("id"), owner()));
            var domain = root.join("domain", jakarta.persistence.criteria.JoinType.LEFT);
            predicates.add(archivedDomains ? cb.isTrue(domain.get("archived"))
                    : cb.or(cb.isNull(domain.get("id")), cb.isFalse(domain.get("archived"))));
            if (domainId != null) predicates.add(cb.equal(root.get("domain").get("id"), domainId));
            if (unclassified) predicates.add(cb.isNull(root.get("domain")));
            if (selected != null) predicates.add(cb.equal(root.get("status"), selected));
            if (actionable) predicates.add(root.get("status").in(ThinkingStatus.INCUBATING, ThinkingStatus.THINKING, ThinkingStatus.TRYING));
            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.strip().toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                var textPredicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
                for (String field : List.of("title", "description", "currentFocus", "nextStep",
                        "conclusion", "historyText", "latestText")) {
                    textPredicates.add(cb.like(cb.lower(cb.coalesce(root.get(field), "")), pattern, '\\'));
                }
                predicates.add(cb.or(textPredicates.toArray(jakarta.persistence.criteria.Predicate[]::new)));
            }
            if ("latest".equals(sort) && query != null && query.getResultType() != Long.class) {
                query.orderBy(cb.desc(cb.selectCase().when(cb.isNull(root.get("latestCreatedAt")), 0).otherwise(1)),
                        cb.desc(root.get("latestCreatedAt")), cb.desc(root.get("id")));
            }
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        String field = switch (sort == null ? "" : sort) {
            case "created" -> "createdAt";
            case "latest" -> "latestCreatedAt";
            default -> "updatedAt";
        };
        var result = issues.findSummaries(spec, PageRequest.of(Math.max(0, page), Math.max(1, Math.min(50, size)),
                "latest".equals(sort) ? Sort.unsorted() : Sort.by(Sort.Order.desc(field), Sort.Order.desc("id"))));
        return new PageResponse<>(result.getContent(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    public ThinkingResponses.Issue get(Long id) { return view(issue(id), false); }
    public ThinkingResponses.Content content(Long id) { return contentView(issue(id)); }

    @Transactional
    public ThinkingResponses.Issue create(ThinkingRequests.Create request) {
        var user = locks.lockOwner(owner());
        String fingerprint = fingerprint(request);
        var existing = issues.findByUserIdAndCreateRequestId(owner(), request.requestId());
        if (existing.isPresent()) {
            if (!fingerprint.equals(existing.get().getCreateFingerprint())) throw conflict("同一建立請求的內容不同");
            return view(existing.get(), false);
        }
        var issue = new ThinkingIssue();
        issue.setUser(user);
        issue.setTitle(text(request.title(), 255, true).strip());
        issue.setDomain(request.domainId() == null ? null : assignableDomain(request.domainId(), null));
        issue.setDescription(text(request.description(), INFO_LIMIT, false));
        issue.setCurrentFocus(text(request.currentFocus(), INFO_LIMIT, false));
        issue.setNextStep(text(request.nextStep(), INFO_LIMIT, false));
        issue.setConclusion(text(request.conclusion(), INFO_LIMIT, false));
        issue.setCreateRequestId(request.requestId());
        issue.setCreateFingerprint(fingerprint);
        issue.setCreatedAt(now());
        issue.setUpdatedAt(issue.getCreatedAt());
        return view(issues.saveAndFlush(issue), false);
    }

    @Transactional
    public ThinkingResponses.Issue updateInfo(Long id, JsonNode patch) {
        lock();
        var issue = issue(id);
        Set<String> allowed = Set.of("title", "description", "currentFocus", "nextStep", "conclusion",
                "domainId", "status", "expectedInfoVersion");
        if (!patch.isObject() || patch.properties().stream().anyMatch(p -> !allowed.contains(p.getKey()))) {
            throw bad("包含不支援的議題欄位");
        }
        version(issue.getInfoVersion(), number(patch, "expectedInfoVersion"));
        if (patch.has("title")) issue.setTitle(text(string(patch, "title"), 255, true).strip());
        if (patch.has("description")) issue.setDescription(text(string(patch, "description"), INFO_LIMIT, false));
        if (patch.has("currentFocus")) issue.setCurrentFocus(text(string(patch, "currentFocus"), INFO_LIMIT, false));
        if (patch.has("nextStep")) issue.setNextStep(text(string(patch, "nextStep"), INFO_LIMIT, false));
        if (patch.has("conclusion")) issue.setConclusion(text(string(patch, "conclusion"), INFO_LIMIT, false));
        if (patch.has("status")) issue.setStatus(status(string(patch, "status")));
        if (patch.has("domainId")) issue.setDomain(patch.get("domainId").isNull() ? null : assignableDomain(number(patch, "domainId"), issue.getDomain()));
        issue.setInfoVersion(issue.getInfoVersion() + 1);
        touch(issue);
        issues.flush();
        return view(issue, false);
    }

    @Transactional
    public ThinkingResponses.Appended append(Long id, ThinkingRequests.Append request) {
        lock();
        var issue = issue(id);
        String value = text(request.text(), LATEST_LIMIT, true);
        String fingerprint = fingerprint(request);
        var previous = appends.findByIssueIdAndRequestId(id, request.requestId());
        if (previous.isPresent()) {
            if (!previous.get().getPayloadFingerprint().equals(fingerprint)) throw conflict("同一紀錄請求的內容不同");
            return new ThinkingResponses.Appended(request.requestId(), true, view(issue, false));
        }
        version(issue.getContentVersion(), request.expectedContentVersion());
        if (issue.getRecordCount() >= MAX_COUNT) throw conflict("紀錄次數已達上限，請先調整次數");
        String history = issue.getHistoryText();
        if (issue.getLatestText() != null) {
            String stamp = issue.getLatestCreatedAt().withZoneSameInstant(clock.getZone())
                    .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX"));
            history += (history.isEmpty() ? "" : "\n\n") + "【" + stamp + "】\n" + issue.getLatestText();
        }
        issue.setHistoryText(text(history, HISTORY_LIMIT, false));
        issue.setLatestText(value);
        issue.setLatestCreatedAt(now());
        issue.setLatestEditedAt(null);
        issue.setRecordCount(issue.getRecordCount() + 1);
        issue.setContentVersion(issue.getContentVersion() + 1);
        issue.setCounterVersion(issue.getCounterVersion() + 1);
        touch(issue);
        var receipt = new ThinkingAppendRequest();
        receipt.setIssue(issue);
        receipt.setRequestId(request.requestId());
        receipt.setPayloadFingerprint(fingerprint);
        receipt.setAppliedContentVersion(issue.getContentVersion());
        receipt.setCreatedAt(issue.getLatestCreatedAt());
        appends.save(receipt);
        issues.flush();
        return new ThinkingResponses.Appended(request.requestId(), false, view(issue, false));
    }

    @Transactional
    public ThinkingResponses.Content updateContent(Long id, ThinkingRequests.Content request, boolean latest) {
        lock();
        var issue = issue(id);
        version(issue.getContentVersion(), request.expectedContentVersion());
        if (latest) {
            if (issue.getLatestText() == null) throw conflict("尚無最新內容，請使用＋紀錄");
            issue.setLatestText(text(request.text(), LATEST_LIMIT, true));
            issue.setLatestEditedAt(now());
        } else issue.setHistoryText(text(request.text(), HISTORY_LIMIT, false));
        issue.setContentVersion(issue.getContentVersion() + 1);
        touch(issue);
        issues.flush();
        return contentView(issue);
    }

    @Transactional
    public ThinkingResponses.Issue counter(Long id, ThinkingRequests.Counter request) {
        lock();
        var issue = issue(id);
        version(issue.getCounterVersion(), request.expectedCounterVersion());
        issue.setRecordCount(request.value());
        issue.setCounterVersion(issue.getCounterVersion() + 1);
        touch(issue);
        issues.flush();
        return view(issue, false);
    }

    public ThinkingResponses.Materials materials(Long id) {
        var issue = issue(id);
        return new ThinkingResponses.Materials(issue.getMaterialsVersion(),
                materials.findByIssueIdOrderByIdAsc(id).stream().map(this::materialView).toList());
    }

    @Transactional
    public ThinkingResponses.Materials saveMaterial(Long id, Long materialId, ThinkingRequests.MaterialSave request) {
        lock();
        var issue = issue(id);
        version(issue.getMaterialsVersion(), request.expectedMaterialsVersion());
        var material = materialId == null ? new ThinkingMaterial()
                : materials.findById(materialId).filter(m -> m.getIssue().getId().equals(id)).orElseThrow(this::missing);
        var input = MaterialLinkValidator.required(request.material());
        if (materialId == null) { material.setIssue(issue); material.setCreatedAt(now()); }
        material.setUrl(input.url()); material.setLabel(input.label()); material.setNote(input.note());
        material.setUpdatedAt(now());
        materials.save(material);
        issue.setMaterialsVersion(issue.getMaterialsVersion() + 1);
        touch(issue);
        materials.flush();
        issues.flush();
        return materials(id);
    }

    @Transactional
    public ThinkingResponses.Materials deleteMaterial(Long id, Long materialId, long expectedVersion) {
        lock();
        var issue = issue(id);
        version(issue.getMaterialsVersion(), expectedVersion);
        var material = materials.findById(materialId)
                .filter(m -> m.getIssue().getId().equals(id)).orElseThrow(this::missing);
        materials.delete(material);
        issue.setMaterialsVersion(issue.getMaterialsVersion() + 1);
        touch(issue);
        materials.flush();
        issues.flush();
        return materials(id);
    }

    public List<ThinkingResponses.Work> linkedWorks(Long id) {
        issue(id);
        return sources.findByIssueIdAndWorkUserId(id, owner()).stream()
                .map(s -> new ThinkingResponses.Work(s.getWork().getId(), s.getWork().getTitle(), s.getWork().isArchived())).toList();
    }

    @Transactional
    public void delete(Long id, long expectedVersion) {
        lock();
        var issue = issue(id);
        version(issue.getRowVersion(), expectedVersion);
        var links = sources.findByIssueIdAndWorkUserId(id, owner());
        links.stream().map(s -> s.getWork()).distinct().forEach(w -> w.setSourcesVersion(w.getSourcesVersion() + 1));
        sources.deleteAll(links);
        sources.flush();
        issues.delete(issue);
        issues.flush();
    }

    @Transactional
    public void clearOwner(Long owner) {
        issues.deleteAll(issues.findByUserId(owner));
        issues.flush();
        domains.deleteAll(domains.findByUserIdOrderByNameAscIdAsc(owner));
        domains.flush();
    }

    private void applyDomain(ThinkingDomain domain, ThinkingRequests.DomainSave request) {
        domain.setName(text(request.name(), 255, true).strip());
        domain.setDescription(text(request.description(), INFO_LIMIT, false));
        domain.setDesiredChange(text(request.desiredChange(), INFO_LIMIT, false));
        String color = request.themeColor() == null ? "LEAF" : request.themeColor();
        if (!COLORS.contains(color)) throw bad("無效領域識別色");
        domain.setThemeColor(color);
        domain.setUpdatedAt(now());
    }

    public static ThinkingResponses.Issue view(ThinkingIssue i, boolean compact) {
        return new ThinkingResponses.Issue(i.getId(), i.getTitle(),
                compact ? preview(i.getDescription(), 300) : i.getDescription(),
                compact ? preview(i.getCurrentFocus(), 400) : i.getCurrentFocus(),
                compact ? preview(i.getNextStep(), 400) : i.getNextStep(),
                compact ? preview(i.getConclusion(), 300) : i.getConclusion(), i.getStatus(),
                i.getDomain() == null ? null : new ThinkingResponses.DomainRef(i.getDomain().getId(), i.getDomain().getName()),
                preview(i.getLatestText(), 600), compact ? null : i.getLatestText(),
                i.getLatestCreatedAt(), i.getLatestEditedAt(), !i.getHistoryText().isEmpty(),
                i.getRecordCount(), i.getInfoVersion(), i.getContentVersion(), i.getCounterVersion(), i.getMaterialsVersion(),
                i.getRowVersion(), i.getCreatedAt(), i.getUpdatedAt());
    }

    private ThinkingResponses.Domain domainView(ThinkingDomain d) {
        return new ThinkingResponses.Domain(d.getId(), d.getName(), d.getDescription(), d.getDesiredChange(),
                d.getThemeColor(), d.getVersion(), d.getCreatedAt(), d.getUpdatedAt(), d.isArchived(), d.getDisplayOrder());
    }
    private ThinkingResponses.Content contentView(ThinkingIssue i) {
        return new ThinkingResponses.Content(i.getHistoryText(), i.getLatestText(), i.getLatestCreatedAt(),
                i.getLatestEditedAt(), i.getContentVersion(), i.getRowVersion());
    }
    private ThinkingResponses.Material materialView(ThinkingMaterial m) {
        return new ThinkingResponses.Material(m.getId(), m.getUrl(), m.getLabel(), m.getNote(), m.getCreatedAt(), m.getUpdatedAt());
    }
    private ThinkingDomain domain(Long id) { return domains.findByIdAndUserId(id, owner()).orElseThrow(this::missing); }
    private ThinkingDomain assignableDomain(Long id, ThinkingDomain current) {
        var selected = domain(id);
        if (selected.isArchived() && (current == null || !current.getId().equals(id))) {
            throw conflict("領域已封存，請先還原或選擇其他領域");
        }
        return selected;
    }
    private ThinkingIssue issue(Long id) { return issues.findByIdAndUserId(id, owner()).orElseThrow(this::missing); }
    private Long owner() {
        var id = SecurityUtil.getCurrentUserId();
        if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "請先登入");
        return id;
    }
    private void lock() { locks.lockOwner(owner()); }
    private ZonedDateTime now() { return ZonedDateTime.now(clock); }
    private void touch(ThinkingIssue issue) {
        var value = now();
        issue.setUpdatedAt(issue.getUpdatedAt() != null && !value.isAfter(issue.getUpdatedAt())
                ? issue.getUpdatedAt().plusNanos(1000) : value);
    }
    private void version(long current, Long expected) {
        if (expected == null || current != expected) throw conflict("資料已有更新，草稿已保留，請先核對最新內容");
    }
    private ThinkingStatus status(String value) {
        try { return ThinkingStatus.valueOf(value); }
        catch (RuntimeException e) { throw bad("無效議題狀態"); }
    }
    private String string(JsonNode body, String field) {
        var value = body.get(field);
        if (value == null || value.isNull()) return null;
        if (!value.isTextual()) throw bad("文字欄位格式錯誤");
        return value.asText();
    }
    private Long number(JsonNode body, String field) {
        var value = body.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong()) throw bad("數字欄位格式錯誤");
        return value.asLong();
    }
    private String fingerprint(Object value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(json.writeValueAsString(value).getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到資料"); }
}
