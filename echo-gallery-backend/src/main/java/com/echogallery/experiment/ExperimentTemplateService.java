package com.echogallery.experiment;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.echogallery.common.PageResponse;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class ExperimentTemplateService {
    private final ExperimentTemplateRepository templates;
    private final ExperimentRepository experiments;
    private final ExperimentTopicRepository topics;
    private final ExperimentTaskService tasks;
    private final ExperimentRecordRepository records;
    private final ObjectMapper json;
    private final com.echogallery.user.UserLockService userLocks;

    @Transactional(readOnly = true)
    public PageResponse<ExperimentTemplateResponse> list(boolean archived, Long experimentId, String keyword, int requestedPage, int requestedSize) {
        int page = Math.max(0, requestedPage), size = Math.max(1, Math.min(50, requestedSize));
        var result = templates.search(owner(), archived, experimentId, keyword == null ? "" : keyword.strip(), PageRequest.of(page, size));
        var ids = result.getContent().stream().map(ExperimentTemplate::getId).toList();
        Map<Long, Long> counts = ids.isEmpty() ? Map.of() : records.countByTemplateIds(ids).stream()
                .collect(Collectors.toMap(ExperimentRecordRepository.TemplateRecordCount::getTemplateId, ExperimentRecordRepository.TemplateRecordCount::getRecordCount));
        return new PageResponse<>(result.getContent().stream().map(t -> response(t, counts.getOrDefault(t.getId(), 0L))).toList(), page, size, result.getTotalElements(), result.getTotalPages());
    }

    @Transactional
    public ExperimentTemplateResponse create(ExperimentTemplateRequests.Save request) {
        userLocks.lockOwner(owner());
        var experiment = experiments.findByIdAndUserId(request.experimentId(), owner()).orElseThrow(this::missing);
        validatePreset(request.preset(), experiment.getId());
        var saved = templates.save(new ExperimentTemplate(experiment, request.method().strip(), json.writeValueAsString(normalizePreset(request.preset()))));
        return response(saved, 0);
    }

    @Transactional(readOnly = true)
    public ExperimentTemplateResponse get(Long id) {
        var template = templates.findById(id).filter(t -> t.getExperiment().getUser().getId().equals(owner())).orElseThrow(this::missing);
        return response(template, records.countByLinkedTemplateId(id));
    }

    @Transactional
    public ExperimentTemplateResponse update(Long id, ExperimentTemplateRequests.Save request) {
        var template = locked(id, request.expectedVersion());
        if (!template.getExperiment().getId().equals(request.experimentId())) throw bad("不可將探索模板移至其他研究領域");
        validatePreset(request.preset(), request.experimentId());
        template.update(request.method().strip(), json.writeValueAsString(normalizePreset(request.preset())));
        templates.flush();
        return response(template, records.countByLinkedTemplateId(id));
    }

    @Transactional
    public ExperimentTemplateResponse state(Long id, ExperimentTemplateRequests.State request, boolean archive) {
        var template = locked(id, request.expectedVersion());
        if (archive) template.setArchived(request.value()); else template.setPinned(request.value());
        templates.flush();
        return response(template, records.countByLinkedTemplateId(id));
    }

    @Transactional
    public void delete(Long id, Long version) {
        var template = locked(id, version);
        if (records.countByLinkedTemplateId(id) > 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "已有探索紀錄關聯此試法，請改用封存");
        templates.delete(template);
        templates.flush();
    }

    @Transactional
    public ExperimentTemplate resolveForRecord(Long id, Long experimentId, Long existingId) {
        userLocks.lockOwner(owner());
        var template = templates.lockOwned(id, owner()).orElseThrow(this::missing);
        if (!template.getExperiment().getId().equals(experimentId)) throw bad("試法不屬於目前研究領域");
        if (template.isArchived() && !id.equals(existingId)) throw new ResponseStatusException(HttpStatus.CONFLICT, "試法已封存，請重新選擇");
        return template;
    }

    private ExperimentTemplateRequests.Preset normalizePreset(ExperimentTemplateRequests.Preset preset) {
        var normalized = preset.references().stream().map(reference -> {
            var material = com.echogallery.material.MaterialLinkValidator.required(reference.material());
            return new ExperimentRecordReferenceRequest(null, material.url(), material.label(), material.note());
        }).toList();
        return new ExperimentTemplateRequests.Preset(preset.linkedTaskCardId(), preset.topicIds(), preset.title(),
                preset.content(), preset.understandingNode(), preset.methodCandidate(), preset.highlight(), normalized);
    }
    private void validatePreset(ExperimentTemplateRequests.Preset preset, Long experimentId) {
        if (preset.linkedTaskCardId() != null) tasks.resolveRecordSource(preset.linkedTaskCardId(), experimentId, owner());
        if (preset.topicIds() != null) {
            var ids = preset.topicIds().stream().distinct().toList();
            long found = topics.findByExperimentIdOrdered(experimentId).stream().filter(t -> ids.contains(t.getId())).count();
            if (found != ids.size() || ids.contains(null)) throw bad("部分探索主題不存在或不屬於目前研究領域");
        }
        if (preset.references() != null) for (var ref : preset.references()) {
            if (ref == null || ref.id() != null) throw bad("模板素材不能帶探索紀錄素材的 ID");
            com.echogallery.material.MaterialLinkValidator.required(ref.material());
        }
    }
    private ExperimentTemplate locked(Long id, Long version) {
        userLocks.lockOwner(owner());
        var template = templates.lockOwned(id, owner()).orElseThrow(this::missing);
        if (version == null || version != template.getVersion()) throw new ResponseStatusException(HttpStatus.CONFLICT, "探索模板已有較新內容，請重新載入");
        return template;
    }
    private ExperimentTemplateResponse response(ExperimentTemplate t, long count) {
        return new ExperimentTemplateResponse(t.getId(), t.getExperiment().getId(), t.getExperiment().getTitle(), t.getExperiment().isArchived(), t.getMethod(), json.readValue(t.getPresetJson(), ExperimentTemplateRequests.Preset.class), t.isArchived(), t.isPinned(), t.getVersion(), count, t.getUpdatedAt());
    }
    private Long owner() { Long id = SecurityUtil.getCurrentUserId(); if (id == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "需要登入"); return id; }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到探索模板"); }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
