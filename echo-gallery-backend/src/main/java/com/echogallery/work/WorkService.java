package com.echogallery.work;

import java.net.URI;
import java.time.*;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.echogallery.material.MaterialLinkInput;
import com.echogallery.material.MaterialLinkValidator;
import com.echogallery.common.PageResponse;
import com.echogallery.thinking.*;
import com.echogallery.treasure.*;
import com.echogallery.user.UserLockService;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class WorkService {
    private final CreativeWorkRepository works;
    private final WorkSourceRepository sources;
    private final ThinkingDomainRepository domains;
    private final ThinkingIssueRepository thinkingIssues;
    private final TreasureRepository treasures;
    private final TreasureService treasureService;
    private final UserLockService userLocks;
    private final Clock clock;

    public record Summary(Long id, String title, String description, Long domainId, String domainTitle,
            CreativeWork.Mode editorMode, CreativeWork.Stage stage, String nextStep, boolean published,
            boolean archived, Long treasureId, ZonedDateTime editedAt, Integer characterCount) {}
    public record Detail(Summary work, String body, long bodyVersion, String ideas, long ideasVersion, String manuscript, long manuscriptVersion, String externalUrl, LocalDate firstCompletedOn,
            ZonedDateTime stageChangedAt, String shareUrl, LocalDate sharedOn, String shareNote) {}
    public record SourceView(Long id, WorkSource.Kind kind, MaterialLinkInput material, Long issueId,
            String title, String text, Long domainId, String domainTitle, boolean archived, String tryText, String discovery) {}
    public record SourceCollection(long version, List<SourceView> items) {}
    public record Usage(Long issueId, Long workId, String title, boolean archived) {}
    public record DomainOption(Long id, String title, boolean archived) {}
    public record SavedBody(String body, long bodyVersion, ZonedDateTime editedAt) {}

    public PageResponse<Summary> list(String keyword, List<Long> domainIds, boolean unassigned,
            List<CreativeWork.Stage> stages, Boolean published, Boolean archived, int page, int size) {
        Specification<CreativeWork> spec = (r, q, cb) -> {
            var p = new ArrayList<jakarta.persistence.criteria.Predicate>();
            p.add(cb.equal(r.get("user").get("id"), owner()));
            if (archived != null) p.add(cb.equal(r.get("archived"), archived));
            if (!domainIds.isEmpty() || unassigned) {
                var experiment = r.join("domain", jakarta.persistence.criteria.JoinType.LEFT);
                var selected = experiment.get("id").in(domainIds);
                p.add(unassigned ? cb.or(cb.isNull(experiment.get("id")), selected) : selected);
            }
            if (!stages.isEmpty()) p.add(r.get("stage").in(stages));
            if (published != null) p.add(cb.equal(r.get("published"), published));
            if (keyword != null && !keyword.isBlank()) p.add(cb.like(cb.lower(r.get("title")), like(keyword), '\\'));
            return cb.and(p.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return page(works.findAll(spec, paging(page, size).withSort(Sort.by(Sort.Direction.DESC, "editedAt", "id"))), this::summary);
    }
    public Detail detail(Long id) { return detail(owned(id)); }
    public List<Summary> fromTreasure(Long id) {
        treasureOwned(id);
        return works.findByTreasureIdAndUserIdOrderByEditedAtDescIdDesc(id, owner()).stream().map(this::summary).toList();
    }
    public PageResponse<Summary> treasureCandidates(Long treasureId, String keyword, int page, int size) {
        treasureOwned(treasureId);
        Specification<CreativeWork> spec = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("user").get("id"), owner()));
            predicates.add(cb.isFalse(root.get("archived")));
            if (keyword != null && !keyword.isBlank()) predicates.add(cb.like(cb.lower(root.get("title")), like(keyword), '\\'));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return page(works.findAll(spec, paging(page, size).withSort(Sort.by(Sort.Direction.DESC, "editedAt", "id"))), this::summary);
    }
    public List<DomainOption> domains() {
        return domains.findByUserIdOrderByDisplayOrderAscIdAsc(owner()).stream().map(e -> new DomainOption(e.getId(), e.getName(), e.isArchived())).toList();
    }
    @Transactional public Detail create(WorkRequests.Info request) {
        var user = userLocks.lockOwner(owner());
        var w = new CreativeWork(); w.setUser(user); w.setCreatedAt(now()); w.setStageChangedAt(now());
        info(w, request); works.saveAndFlush(w);
        if (request.sources() != null && !request.sources().isEmpty()) addSources(w.getId(), new WorkRequests.Sources(0L, request.sources()));
        return detail(w);
    }
    @Transactional public Detail update(Long id, WorkRequests.Info request) {
        lock(); var w = active(id); info(w, request); return detail(w);
    }
    @Transactional public SavedBody saveBody(Long id, WorkRequests.Body request) {
        return saveSection(id, CreativeWork.Section.FOCUS, request);
    }
    @Transactional public SavedBody saveSection(Long id, CreativeWork.Section section, WorkRequests.Body request) {
        lock(); var w = active(id);
        var current = switch (section) { case FOCUS -> w.getBody(); case IDEAS -> w.getIdeas(); case MANUSCRIPT -> w.getManuscript(); };
        long version = switch (section) { case FOCUS -> w.getBodyVersion(); case IDEAS -> w.getIdeasVersion(); case MANUSCRIPT -> w.getManuscriptVersion(); };
        if (version != request.expectedVersion()) fail(HttpStatus.CONFLICT, "這個區域已有較新內容，請保留目前草稿再重新載入");
        if (!current.equals(request.body())) {
            version++;
            switch (section) {
                case FOCUS -> { w.setBody(request.body()); w.setBodyVersion(version); }
                case IDEAS -> { w.setIdeas(request.body()); w.setIdeasVersion(version); }
                case MANUSCRIPT -> { w.setManuscript(request.body()); w.setManuscriptVersion(version); }
            }
            w.setEditedAt(now());
        }
        return new SavedBody(request.body(), version, w.getEditedAt());
    }
    @Transactional public Detail nextStep(Long id, WorkRequests.NextStep request) {
        lock(); var w = active(id);
        if (!Objects.equals(w.getNextStep(), request.nextStep())) { w.setNextStep(request.nextStep()); w.setEditedAt(now()); }
        return detail(w);
    }
    @Transactional public Detail stage(Long id, WorkRequests.Stage request) {
        lock(); var w = active(id);
        if (request.firstCompletedOn() != null && request.firstCompletedOn().isAfter(LocalDate.now(clock))) fail(HttpStatus.BAD_REQUEST, "完成日期不可晚於今天");
        if (w.getStage() != request.stage() || !Objects.equals(w.getFirstCompletedOn(), request.firstCompletedOn())) {
            if (w.getStage() != request.stage()) { w.setStage(request.stage()); w.setStageChangedAt(now()); }
            w.setFirstCompletedOn(request.firstCompletedOn()); w.setEditedAt(now());
        }
        return detail(w);
    }
    @Transactional public Detail share(Long id, WorkRequests.Share request) {
        lock(); var w = active(id); String shareUrl = url(request.shareUrl());
        if (request.sharedOn() != null && request.sharedOn().isAfter(LocalDate.now(clock))) fail(HttpStatus.BAD_REQUEST, "分享日期不可晚於今天");
        if (w.isPublished() != request.published() || !Objects.equals(w.getShareUrl(), shareUrl) || !Objects.equals(w.getSharedOn(), request.sharedOn()) || !Objects.equals(w.getShareNote(), request.shareNote())) {
            w.setShareUrl(shareUrl); w.setPublished(request.published()); w.setSharedOn(request.sharedOn()); w.setShareNote(request.shareNote()); w.setEditedAt(now());
        }
        return detail(w);
    }
    @Transactional public Detail archive(Long id, boolean archived) {
        lock(); var w = owned(id); w.setArchived(archived); return detail(w);
    }
    @Transactional public void delete(Long id) { lock(); works.delete(owned(id)); }
    public SourceCollection sources(Long id) {
        var work = owned(id);
        return new SourceCollection(work.getSourcesVersion(), sources.findByWorkIdOrderByIdDesc(id).stream().map(this::sourceView).toList());
    }
    @Transactional public SourceCollection addSources(Long id, WorkRequests.Sources request) {
        lock(); var work = active(id); checkSourcesVersion(work, request.expectedVersion());
        boolean changed = false;
        for (var input : request.sources()) {
            if (input.kind() == null) fail(HttpStatus.BAD_REQUEST, "請指定素材連結或議題");
            var source = new WorkSource(); source.setWork(work); source.setKind(input.kind());
            if (input.kind() == WorkSource.Kind.LINK) {
                if (input.issueId() != null) fail(HttpStatus.BAD_REQUEST, "素材連結不能同時指定探索紀錄");
                applyMaterial(source, input.material());
            } else {
                if (input.issueId() == null || input.material() != null) fail(HttpStatus.BAD_REQUEST, "議題來源只能指定議題");
                var record = thinkingIssues.findById(input.issueId())
                        .filter(item -> item.getUser().getId().equals(owner()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "指定的議題不存在或不可使用"));
                if (sources.existsByWorkIdAndIssueId(id, record.getId())) continue;
                source.setIssue(record);
            }
            sources.saveAndFlush(source);
            changed = true;
        }
        if (changed) work.setSourcesVersion(work.getSourcesVersion() + 1);
        return sources(id);
    }
    @Transactional public SourceCollection updateMaterial(Long id, Long sourceId, WorkRequests.Material request) {
        lock(); var work = active(id); checkSourcesVersion(work, request.expectedVersion());
        var source = sourceOwned(id, sourceId);
        if (source.getKind() != WorkSource.Kind.LINK) fail(HttpStatus.BAD_REQUEST, "議題來源不能改成素材連結");
        var material = MaterialLinkValidator.required(request.material());
        if (!Objects.equals(source.getUrl(), material.url()) || !Objects.equals(source.getLabel(), material.label()) || !Objects.equals(source.getNote(), material.note())) {
            applyMaterial(source, material);
            work.setSourcesVersion(work.getSourcesVersion() + 1);
        }
        return sources(id);
    }
    @Transactional public SourceCollection removeSource(Long id, Long sourceId, Long expectedVersion) {
        lock(); var work = active(id); checkSourcesVersion(work, expectedVersion);
        sources.delete(sourceOwned(id, sourceId));
        sources.flush();
        work.setSourcesVersion(work.getSourcesVersion() + 1);
        return sources(id);
    }
    private WorkSource sourceOwned(Long id, Long sourceId) {
        return sources.findById(sourceId).filter(source -> source.getWork().getId().equals(id)).orElseThrow(this::missing);
    }
    private void checkSourcesVersion(CreativeWork work, Long expectedVersion) {
        if (expectedVersion == null || expectedVersion != work.getSourcesVersion()) fail(HttpStatus.CONFLICT, "作品來源已有更新，請保留草稿並重新載入");
    }
    private void applyMaterial(WorkSource source, MaterialLinkInput input) {
        var material = MaterialLinkValidator.required(input);
        source.setUrl(material.url()); source.setLabel(material.label()); source.setNote(material.note());
    }
    private SourceView sourceView(WorkSource source) {
        if (source.getKind() == WorkSource.Kind.ISSUE) return record(source.getId(), source.getIssue());
        var material = new MaterialLinkInput(source.getUrl(), source.getLabel(), source.getNote());
        return new SourceView(source.getId(), WorkSource.Kind.LINK, material, null,
                material.label() == null ? material.url() : material.label(), material.note() == null ? "" : material.note(), null, null, false, null, null);
    }
    public List<Usage> usages(List<Long> cardIds, List<Long> issueIds) {
        if (!cardIds.isEmpty()) fail(HttpStatus.GONE, "收藏卡片的作品反查已退場");
        if (issueIds.size() > 100) fail(HttpStatus.BAD_REQUEST, "一次最多查詢 100 筆紀錄");
        if (issueIds.isEmpty()) return List.of();
        return sources.issueUsages(owner(), issueIds).stream()
                .map(source -> new Usage(source.getIssue().getId(), source.getWork().getId(), source.getWork().getTitle(), source.getWork().isArchived())).toList();
    }
    public PageResponse<SourceView> candidates(String kind, String keyword, Long domainId, int page, int size) {
        if ("CARD".equals(kind) || "RECORD".equals(kind)) fail(HttpStatus.GONE, "舊來源選取已退場，請重新整理");
        if (!"ISSUE".equals(kind)) fail(HttpStatus.BAD_REQUEST, "候選僅接受議題");
        if (domainId != null) domains.findByIdAndUserId(domainId, owner()).orElseThrow(this::missing);
        Specification<ThinkingIssue> spec = (root, query, cb) -> {
            var predicates = new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("user").get("id"), owner()));
            if (domainId != null) predicates.add(cb.equal(root.get("domain").get("id"), domainId));
            if (keyword != null && !keyword.isBlank()) predicates.add(cb.or(
                    cb.like(cb.lower(root.get("title")), like(keyword), '\\'),
                    cb.like(cb.lower(root.get("currentFocus")), like(keyword), '\\')));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
        return page(thinkingIssues.findSummaries(spec, paging(page, size).withSort(Sort.by(Sort.Direction.DESC, "updatedAt", "id"))),
                item -> new SourceView(null, WorkSource.Kind.ISSUE, null, item.id(), item.title(), item.latestPreview(),
                        item.domain() == null ? null : item.domain().id(), item.domain() == null ? null : item.domain().name(),
                        false, null, null));
    }
    @Transactional public Detail link(Long id, Long treasureId) {
        lock(); var w = linkable(id);
        var t = treasureOwned(treasureId);
        if (t.isArchived()) fail(HttpStatus.CONFLICT, "展品已封存，請先還原");
        if (works.findByTreasureIdAndUserIdOrderByEditedAtDescIdDesc(treasureId, owner()).size() >= 100) fail(HttpStatus.CONFLICT, "展品最多收錄 100 件作品");
        w.setTreasure(t); return detail(w);
    }
    @Transactional public Detail createTreasure(Long id, TreasureRequests.Content request) {
        lock(); var w = linkable(id);
        var t = treasureService.create(request);
        w.setTreasure(treasures.findById(t.id()).orElseThrow(this::missing));
        return detail(w);
    }
    @Transactional public Detail unlink(Long id) { lock(); var w = active(id); if (w.getTreasure() != null && w.getTreasure().isArchived()) fail(HttpStatus.CONFLICT, "展品已封存，請先還原"); w.setTreasure(null); return detail(w); }
    @Transactional public List<Summary> replaceTreasureWorks(Long treasureId, WorkRequests.TreasureWorks request) {
        lock(); var treasure = treasureOwned(treasureId);
        if (treasure.isArchived()) fail(HttpStatus.CONFLICT, "展品已封存，請先還原");
        var existing = works.findByTreasureIdAndUserIdOrderByEditedAtDescIdDesc(treasureId, owner());
        var existingIds = existing.stream().map(CreativeWork::getId).collect(java.util.stream.Collectors.toSet());
        if (!existingIds.equals(new HashSet<>(request.expectedWorkIds()))) fail(HttpStatus.CONFLICT, "收錄作品已變更，請重新載入後再試");
        var selectedIds = new LinkedHashSet<>(request.workIds());
        var selected = new ArrayList<CreativeWork>();
        for (Long workId : selectedIds) {
            var work = owned(workId);
            if (work.isArchived() && !existingIds.contains(workId)) fail(HttpStatus.CONFLICT, "作品已封存，請先還原");
            if (work.getTreasure() != null && !work.getTreasure().getId().equals(treasureId)) {
                fail(HttpStatus.CONFLICT, "作品已收錄於其他展品，請先解除關聯");
            }
            selected.add(work);
        }
        var selectedIdSet = Set.copyOf(selectedIds);
        for (var work : existing) {
            if (!selectedIdSet.contains(work.getId())) work.setTreasure(null);
        }
        selected.forEach(work -> work.setTreasure(treasure));
        return works.findByTreasureIdAndUserIdOrderByEditedAtDescIdDesc(treasureId, owner()).stream().map(this::summary).toList();
    }
    private CreativeWork linkable(Long id) {
        var w = active(id);
        if (w.getTreasure() != null) fail(HttpStatus.CONFLICT, "作品已收錄於展品，請先解除關聯");
        return w;
    }
    private void info(CreativeWork w, WorkRequests.Info r) {
        if (r.title().isBlank()) fail(HttpStatus.BAD_REQUEST, "請輸入作品名稱");
        ThinkingDomain e = r.domainId() == null ? null : domains.findById(r.domainId()).filter(x -> x.getUser().getId().equals(owner())).orElseThrow(this::missing);
        if (e != null && e.isArchived() && (w.getDomain() == null || !w.getDomain().getId().equals(e.getId()))) fail(HttpStatus.CONFLICT, "領域已封存，請先還原或選擇其他領域");
        String externalUrl = url(r.externalUrl());
        if (!Objects.equals(w.getTitle(), r.title().trim()) || !Objects.equals(w.getDescription(), r.description()) || !Objects.equals(w.getDomain() == null ? null : w.getDomain().getId(), r.domainId()) || w.getEditorMode() != r.editorMode() || !Objects.equals(w.getExternalUrl(), externalUrl)) w.setEditedAt(now());
        w.setTitle(r.title().trim()); w.setDescription(r.description()); w.setDomain(e);
        w.setEditorMode(r.editorMode()); w.setExternalUrl(externalUrl);
    }
    private SourceView record(Long id, ThinkingIssue issue) {
        var domain = issue.getDomain();
        String preview = com.echogallery.thinking.ThinkingText.preview(issue.getLatestText(), 600);
        return new SourceView(id, WorkSource.Kind.ISSUE, null, issue.getId(), issue.getTitle(), preview,
                domain == null ? null : domain.getId(), domain == null ? null : domain.getName(), false, null, null);
    }
    private Summary summary(CreativeWork w) { return new Summary(w.getId(), w.getTitle(), w.getDescription(), w.getDomain() == null ? null : w.getDomain().getId(), w.getDomain() == null ? null : w.getDomain().getName(), w.getEditorMode(), w.getStage(), w.getNextStep(), w.isPublished(), w.isArchived(), w.getTreasure() == null ? null : w.getTreasure().getId(), w.getEditedAt(), w.getEditorMode() == CreativeWork.Mode.INTERNAL ? w.getBody().codePointCount(0, w.getBody().length()) : null); }
    private Detail detail(CreativeWork w) { return new Detail(summary(w), w.getBody(), w.getBodyVersion(), w.getIdeas(), w.getIdeasVersion(), w.getManuscript(), w.getManuscriptVersion(), w.getExternalUrl(), w.getFirstCompletedOn(), w.getStageChangedAt(), w.getShareUrl(), w.getSharedOn(), w.getShareNote()); }
    private CreativeWork owned(Long id) { return works.findByIdAndUserId(id, owner()).orElseThrow(this::missing); }
    private Treasure treasureOwned(Long id) { return treasures.findByIdAndUserId(id, owner()).orElseThrow(this::missing); }
    private CreativeWork active(Long id) { var w = owned(id); if (w.isArchived()) fail(HttpStatus.CONFLICT, "作品已封存，請先還原"); return w; }
    private Long owner() { var id = SecurityUtil.getCurrentUserId(); if (id == null) fail(HttpStatus.UNAUTHORIZED, "尚未登入"); return id; }
    private void lock() { userLocks.lockOwner(owner()); }
    private ZonedDateTime now() { return ZonedDateTime.now(clock); }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到作品或來源"); }
    private static void fail(HttpStatus status, String message) { throw new ResponseStatusException(status, message); }
    private static String url(String input) {
        if (input == null || input.isBlank()) return null;
        try { var u = URI.create(input.trim()); if (("https".equalsIgnoreCase(u.getScheme()) || "http".equalsIgnoreCase(u.getScheme())) && u.getHost() != null && u.getUserInfo() == null) return u.toString(); }
        catch (IllegalArgumentException ignored) { }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "網址須為有效的 HTTP(S) 網址");
    }
    private static String like(String s) { return "%" + s.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"; }
    private static PageRequest paging(int page, int size) { return PageRequest.of(Math.max(0, page), Math.max(1, Math.min(size, 50))); }
    private static <A, B> PageResponse<B> page(Page<A> p, java.util.function.Function<A, B> f) { return new PageResponse<>(p.getContent().stream().map(f).toList(), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages()); }
}
