package com.echogallery.experiment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.card.PageResponse;
import com.echogallery.util.SecurityUtil;

import lombok.RequiredArgsConstructor;

/** 探索紀錄的 owner、版本與重送保護集中於此，避免 UI 依賴舊探索線。 */
@Service
@RequiredArgsConstructor
public class ExperimentRecordService {
    private static final int MAX_PAGE_SIZE = 50;

    private final ExperimentRepository experiments;
    private final ExperimentRecordRepository records;
    private final ExperimentRecordTopicRepository recordTopics;
    private final ExperimentTopicRepository topics;
    private final ExperimentTaskService experimentTasks;
    private final ExperimentTemplateService experimentTemplates;
    private final ExperimentRecordReferenceService referenceService;
    private final com.echogallery.work.WorkSourceRepository workSources;
    private final com.echogallery.goal.GoalActivityRecorder goalActivity;

    @Transactional(readOnly = true)
    public PageResponse<ExperimentRecordResponse> list(Long experimentId, int requestedPage, int requestedSize) {
        return list(experimentId, "", null, null, null, null, null, java.util.List.of(), "ANY", null, null, null, null, requestedPage, requestedSize, "recordedOn,DESC");
    }

    @Transactional(readOnly = true)
    public PageResponse<ExperimentRecordResponse> list(Long experimentId, String keyword, Boolean understandingNode,
            Boolean methodCandidate, ExperimentRecordDraft.Highlight highlight, java.time.LocalDate dateFrom,
            java.time.LocalDate dateTo, java.util.List<Long> requestedTopicIds, String requestedTopicMatch,
            Boolean unclassified, Long linkedTaskCardId, Boolean unlinkedTask, Long linkedTemplateId, int requestedPage, int requestedSize, String sort) {
        if (linkedTaskCardId != null && Boolean.TRUE.equals(unlinkedTask)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "研究問題與未關聯研究問題不可同時使用");
        }
        if (linkedTaskCardId != null) {
            experimentTasks.resolveRecordSource(linkedTaskCardId, experimentId, owner());
        }
        if (linkedTemplateId != null) {
            var template = experimentTemplates.get(linkedTemplateId);
            if (!template.experimentId().equals(experimentId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "試法不屬於目前研究領域");
        }
        if (dateFrom != null && dateTo != null && dateFrom.isAfter(dateTo)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "起始日期不可晚於結束日期");
        }
        int page = Math.max(0, requestedPage);
        int size = Math.max(1, Math.min(requestedSize, MAX_PAGE_SIZE));
        var field = "updatedAt".equalsIgnoreCase(sort == null ? "" : sort.split(",")[0]) ? "updatedAt" : "recordedOn";
        var direction = sort != null && sort.toUpperCase(java.util.Locale.ROOT).endsWith("ASC") ? org.springframework.data.domain.Sort.Direction.ASC : org.springframework.data.domain.Sort.Direction.DESC;
        var topicIds = requestedTopicIds == null ? java.util.List.<Long>of() : requestedTopicIds.stream().filter(java.util.Objects::nonNull).distinct().toList();
        if (!topicIds.isEmpty() && Boolean.TRUE.equals(unclassified)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "主題與未分類條件不可同時使用");
        }
        String topicMatch = "ALL".equalsIgnoreCase(requestedTopicMatch) ? "ALL" : "ANY";
        var filters = ExperimentRecordSpecifications.search(experimentId, owner(),
                keyword == null ? "" : keyword.trim(), understandingNode, methodCandidate, highlight, dateFrom,
                dateTo, topicIds, topicMatch, unclassified, linkedTaskCardId, unlinkedTask, linkedTemplateId);
        var result = records.findAll(filters,
                PageRequest.of(page, size, org.springframework.data.domain.Sort.by(
                        new org.springframework.data.domain.Sort.Order(direction, field),
                        org.springframework.data.domain.Sort.Order.desc("id"))));
        var topicsByRecordId = recordTopics.findByRecordIdIn(result.getContent().stream().map(ExperimentRecord::getId).toList()).stream()
                .collect(java.util.stream.Collectors.groupingBy(link -> link.getRecord().getId(),
                        java.util.stream.Collectors.mapping(link -> ExperimentOrganizationResponses.Topic.from(link.getTopic()), java.util.stream.Collectors.toList())));
        return new PageResponse<>(result.getContent().stream().map(record -> ExperimentRecordResponse.from(record,
                topicsByRecordId.getOrDefault(record.getId(), java.util.List.of()))).toList(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ExperimentRecordResponse get(Long experimentId, Long recordId) {
        var record = ownedRecord(experimentId, recordId);
        return ExperimentRecordResponse.from(record, recordTopics.findByRecordId(recordId).stream()
                .map(link -> ExperimentOrganizationResponses.Topic.from(link.getTopic())).toList());
    }

    @Transactional(readOnly = true)
    public PageResponse<ExperimentRecordResponse> listByLinkedTask(Long taskId, int requestedPage, int requestedSize) {
        experimentTasks.getOwnedTask(taskId);
        int page = Math.max(0, requestedPage);
        int size = Math.max(1, Math.min(requestedSize, MAX_PAGE_SIZE));
        var result = records.findByLinkedTaskCardIdAndExperimentUserIdOrderByRecordedOnDescIdDesc(
                taskId, owner(), PageRequest.of(page, size));
        var topicsByRecordId = recordTopics.findByRecordIdIn(result.getContent().stream().map(ExperimentRecord::getId).toList()).stream()
                .collect(java.util.stream.Collectors.groupingBy(link -> link.getRecord().getId(),
                        java.util.stream.Collectors.mapping(link -> ExperimentOrganizationResponses.Topic.from(link.getTopic()), java.util.stream.Collectors.toList())));
        return new PageResponse<>(result.getContent().stream().map(record -> ExperimentRecordResponse.from(record,
                topicsByRecordId.getOrDefault(record.getId(), java.util.List.of()))).toList(), page, size,
                result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public ExperimentRecordResponse create(Long experimentId, ExperimentRecordRequest request) {
        if (Boolean.TRUE.equals(request.clearLinkedTemplate()) && request.linkedTemplateId() != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不可同時指定及清除試法");
        var draft = request.draft();
        if (request.requestId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "新增探索紀錄需要 requestId");
        }
        var experiment = getOwnedExperiment(experimentId);
        String hash = hash(request);
        var existing = records.findByExperimentIdAndCreateRequestId(experimentId, request.requestId());
        if (existing.isPresent()) {
            if (!existing.get().getCreatePayloadHash().equals(hash)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "同一 requestId 的內容不同，請重新載入後再試");
            }
            return responseWithTopics(existing.get());
        }
        var created = new ExperimentRecord(experiment, request.requestId(), hash, draft);
        if (request.linkedTemplateId() != null) created.setLinkedTemplate(experimentTemplates.resolveForRecord(request.linkedTemplateId(), experimentId, null));
        if (request.linkedTaskCardId() != null) {
            created.setLinkedTaskCard(experimentTasks.resolveRecordSource(
                    request.linkedTaskCardId(), experimentId, owner()));
        }
        created = records.saveAndFlush(created);
        var selectedTopics = replaceTopics(experiment, created, request.topicIds());
        referenceService.replace(experimentId, created.getId(), request.references());
        goalActivity.record("EXPERIMENT_RECORD_CREATED", "experiment-record:" + created.getId(),
                com.echogallery.goal.GoalData.Kind.EXPERIMENT, experimentId,
                java.util.Map.of("recordId", created.getId(), "recordedOn", created.getRecordedOn().toString()));
        return ExperimentRecordResponse.from(created, selectedTopics);
    }

    @Transactional
    public ExperimentRecordResponse update(Long experimentId, Long recordId, ExperimentRecordRequest request) {
        var record = records.lockOwned(recordId, experimentId, owner()).orElseThrow(this::missing);
        if (request.expectedVersion() == null || request.expectedVersion() != record.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "這筆紀錄已有較新內容，請保留草稿後重新載入");
        }
        record.apply(request.draft());
        if (Boolean.TRUE.equals(request.clearLinkedTemplate()) && request.linkedTemplateId() != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不可同時指定及清除試法");
        if (Boolean.TRUE.equals(request.clearLinkedTemplate())) record.setLinkedTemplate(null);
        else if (request.linkedTemplateId() != null) record.setLinkedTemplate(experimentTemplates.resolveForRecord(request.linkedTemplateId(), experimentId, record.getLinkedTemplate() == null ? null : record.getLinkedTemplate().getId()));
        record.setLinkedTaskCard(request.linkedTaskCardId() == null ? null
                : experimentTasks.resolveRecordSource(request.linkedTaskCardId(), experimentId, owner()));
        var selectedTopics = request.topicIds() == null
                ? topicResponses(record)
                : replaceTopics(record.getExperiment(), record, request.topicIds());
        referenceService.replace(experimentId, recordId, request.references());
        records.flush();
        return ExperimentRecordResponse.from(record, selectedTopics);
    }

    @Transactional
    public void delete(Long experimentId, Long recordId, long expectedVersion) {
        var record = records.lockOwned(recordId, experimentId, owner()).orElseThrow(this::missing);
        if (expectedVersion != record.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "這筆紀錄已有較新內容，請重新載入");
        }
        if (workSources.existsByRecordId(recordId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "此探索紀錄已被作品引用，請先移除作品來源後再刪除");
        }
        records.delete(record);
    }

    private Experiment getOwnedExperiment(Long experimentId) {
        return experiments.findByIdAndUserId(experimentId, owner()).orElseThrow(this::missing);
    }

    private ExperimentRecord ownedRecord(Long experimentId, Long recordId) {
        return records.findByIdAndExperimentIdAndExperimentUserId(recordId, experimentId, owner()).orElseThrow(this::missing);
    }

    private java.util.List<ExperimentOrganizationResponses.Topic> replaceTopics(
            Experiment experiment, ExperimentRecord record, java.util.List<Long> requestedTopicIds) {
        var requested = requestedTopicIds == null ? java.util.Set.<Long>of() : requestedTopicIds.stream()
                .filter(java.util.Objects::nonNull).collect(java.util.stream.Collectors.toSet());
        var selected = topics.findByExperimentIdOrdered(experiment.getId()).stream()
                .filter(topic -> requested.contains(topic.getId())).toList();
        if (selected.size() != requested.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "部分主題不存在或不屬於目前實驗");
        }
        recordTopics.deleteByRecordId(record.getId());
        recordTopics.flush();
        recordTopics.saveAll(selected.stream()
                .map(topic -> new ExperimentRecordTopic(experiment, record, topic)).toList());
        return selected.stream().map(ExperimentOrganizationResponses.Topic::from).toList();
    }

    private ExperimentRecordResponse responseWithTopics(ExperimentRecord record) {
        return ExperimentRecordResponse.from(record, topicResponses(record));
    }

    private java.util.List<ExperimentOrganizationResponses.Topic> topicResponses(ExperimentRecord record) {
        return recordTopics.findByRecordId(record.getId()).stream()
                .map(link -> ExperimentOrganizationResponses.Topic.from(link.getTopic())).toList();
    }

    private Long owner() {
        Long owner = SecurityUtil.getCurrentUserId();
        if (owner == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "尚未登入");
        return owner;
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到探索紀錄或實驗");
    }

    private static String hash(ExperimentRecordRequest request) {
        try {
            String value = String.join("\u0000", String.valueOf(request.title()), String.valueOf(request.content()),
                    String.valueOf(request.recordedOn()),
                    String.valueOf(request.understandingNode()), String.valueOf(request.methodCandidate()),
                    String.valueOf(request.highlight()), String.valueOf(request.linkedTaskCardId()),
                    String.valueOf(request.references()),
                    String.valueOf(request.topicIds() == null
                            ? java.util.List.of()
                            : request.topicIds().stream().filter(java.util.Objects::nonNull).distinct().sorted().toList()));
            if (request.linkedTemplateId() != null) value += "\u0000template:" + request.linkedTemplateId();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
