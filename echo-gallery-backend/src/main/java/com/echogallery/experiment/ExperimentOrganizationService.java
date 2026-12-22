package com.echogallery.experiment;

import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExperimentOrganizationService {
    private final ExperimentRepository experiments;
    private final ExperimentRecordRepository records;
    private final ExperimentTopicRepository topics;
    private final ExperimentRecordTopicRepository recordTopics;
    private final com.echogallery.user.UserLockService userLocks;
    private final java.time.Clock clock;

    @Transactional(readOnly = true)
    public List<ExperimentOrganizationResponses.Topic> topics(Long experimentId) {
        owned(experimentId);
        var counts = recordTopics.countByExperiment(experimentId).stream().collect(java.util.stream.Collectors.toMap(ExperimentRecordTopicRepository.TopicCount::getTopicId, ExperimentRecordTopicRepository.TopicCount::getRecordCount));
        return topics.findByExperimentIdOrdered(experimentId).stream().map(topic -> ExperimentOrganizationResponses.Topic.from(topic, counts.getOrDefault(topic.getId(), 0L))).toList();
    }

    @Transactional
    public ExperimentOrganizationResponses.Topic createTopic(Long experimentId, ExperimentOrganizationRequests.Topic request) {
        var experiment = owned(experimentId);
        String name = request.name().trim();
        var topic = new ExperimentTopic(experiment, name, topics.maxDisplayOrderByExperimentId(experimentId) + 1);
        topic.setDescription(normalizeDescription(request.description()));
        try { return ExperimentOrganizationResponses.Topic.from(topics.save(topic)); }
        catch (org.springframework.dao.DataIntegrityViolationException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT, "相同主題已存在"); }
    }

    @Transactional
    public ExperimentOrganizationResponses.Topic renameTopic(Long experimentId, Long topicId, ExperimentOrganizationRequests.Topic request) {
        var topic = ownedTopic(experimentId, topicId);
        topic.rename(request.name().trim());
        if (request.description() != null) topic.setDescription(normalizeDescription(request.description()));
        try { return ExperimentOrganizationResponses.Topic.from(topics.saveAndFlush(topic)); }
        catch (org.springframework.dao.DataIntegrityViolationException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT, "此資料已存在，請更換後重試"); }
    }

    @Transactional
    public ExperimentOrganizationResponses.Topic pinTopic(Long experimentId, Long topicId, Integer slot) {
        if (slot != null && slot == 0) slot = null;
        if (slot != null && (slot < 1 || slot > 3)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "置頂位置必須介於 1 到 3");
        var topic = ownedTopic(experimentId, topicId);
        if (slot != null) {
            final Integer targetSlot = slot;
            topics.findByExperimentIdOrdered(experimentId).stream()
                    .filter(item -> targetSlot.equals(item.getPinnedSlot()) && !item.getId().equals(topicId)).forEach(item -> item.setPinnedSlot(null));
        }
        topic.setPinnedSlot(slot);
        return ExperimentOrganizationResponses.Topic.from(topic);
    }

    @Transactional
    public List<ExperimentOrganizationResponses.Topic> reorderTopics(Long experimentId, ExperimentOrganizationRequests.TopicOrder request) {
        owned(experimentId);
        var current = topics.findByExperimentIdOrdered(experimentId);
        var requested = request.topicIds().stream().filter(java.util.Objects::nonNull).distinct().toList();
        var currentIds = current.stream().map(ExperimentTopic::getId).collect(java.util.stream.Collectors.toSet());
        if (requested.size() != current.size() || !currentIds.equals(new java.util.HashSet<>(requested))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "主題排序必須包含此實驗的全部主題且不可重複");
        }
        var byId = current.stream().collect(java.util.stream.Collectors.toMap(ExperimentTopic::getId, item -> item));
        for (int index = 0; index < requested.size(); index++) byId.get(requested.get(index)).setDisplayOrder(index + 1);
        return topics.findByExperimentIdOrdered(experimentId).stream().map(ExperimentOrganizationResponses.Topic::from).toList();
    }

    @Transactional
    public void deleteTopic(Long experimentId, Long topicId) {
        var topic = ownedTopic(experimentId, topicId);
        recordTopics.deleteByTopicId(topic.getId());
        topics.delete(topic);
    }

    @Transactional
    public List<ExperimentOrganizationResponses.Topic> setRecordTopics(Long experimentId, Long recordId, ExperimentOrganizationRequests.RecordTopics request) {
        userLocks.lockOwner(owner());
        var record = records.lockOwned(recordId, experimentId, owner()).orElseThrow(this::missing);
        if (request.expectedVersion() == null || request.expectedVersion() != record.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "探索紀錄已有更新，請保留草稿並重新載入");
        }
        Set<Long> ids = Set.copyOf(request.topicIds());
        var selected = ids.stream().map(id -> ownedTopic(experimentId, id)).toList();
        record.touch(java.time.ZonedDateTime.now(clock));
        recordTopics.deleteByRecordId(recordId);
        recordTopics.flush();
        selected.forEach(topic -> recordTopics.save(new ExperimentRecordTopic(record.getExperiment(), record, topic)));
        records.flush();
        return selected.stream().map(ExperimentOrganizationResponses.Topic::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ExperimentOrganizationResponses.Topic> recordTopics(Long experimentId, Long recordId) {
        ownedRecord(experimentId, recordId);
        return recordTopics.findByRecordId(recordId).stream().map(link -> ExperimentOrganizationResponses.Topic.from(link.getTopic())).toList();
    }

    private Experiment owned(Long id) { return experiments.findByIdAndUserId(id, owner()).orElseThrow(this::missing); }
    private ExperimentTopic ownedTopic(Long experimentId, Long id) { owned(experimentId); return topics.findByIdAndExperimentId(id, experimentId).orElseThrow(this::missing); }
    private ExperimentRecord ownedRecord(Long experimentId, Long id) { return records.findByIdAndExperimentIdAndExperimentUserId(id, experimentId, owner()).orElseThrow(this::missing); }
    private Long owner() { Long id = SecurityUtil.getCurrentUserId(); if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "需要登入"); return id; }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到實驗資料"); }
    private String normalizeDescription(String value) { return value == null || value.isBlank() ? null : value.strip(); }
}
