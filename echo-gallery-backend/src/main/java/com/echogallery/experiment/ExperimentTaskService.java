package com.echogallery.experiment;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.common.PageResponse;
import com.echogallery.util.SecurityUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExperimentTaskService {
    private static final int MAX_PAGE_SIZE = 50;

    private final ExperimentTaskRepository tasks;
    private final ExperimentRecordRepository records;
    private final ExperimentRepository experiments;
    private final NourishmentFeelingRepository feelings;

    @Transactional(readOnly = true)
    public PageResponse<ExperimentTaskResponse> listGlobal(Long experimentId, Long feelingId,
            String requestedStatus, int requestedPage, int requestedSize) {
        int page = Math.max(0, requestedPage);
        int size = Math.max(1, Math.min(requestedSize, MAX_PAGE_SIZE));
        var result = tasks.searchGlobal(owner(), experimentId, feelingId, statusFilter(requestedStatus),
                pageRequest(page, size));
        return pageResponse(result, page, size);
    }

    @Transactional(readOnly = true)
    public PageResponse<ExperimentTaskResponse> listByExperiment(Long experimentId, Long feelingId,
            String requestedStatus, int requestedPage, int requestedSize) {
        Long userId = owner();
        ownedExperiment(experimentId, userId);
        int page = Math.max(0, requestedPage);
        int size = Math.max(1, Math.min(requestedSize, MAX_PAGE_SIZE));
        var result = tasks.searchByExperiment(experimentId, userId, feelingId, statusFilter(requestedStatus),
                pageRequest(page, size));
        return pageResponse(result, page, size);
    }

    @Transactional
    public ExperimentTaskResponse create(ExperimentTaskRequests.Create request) {
        Long userId = owner();
        Experiment experiment = ownedExperiment(request.experimentId(), userId);
        if (experiment.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "封存中的實驗不可新增研究問題");
        }
        NourishmentFeeling feeling = validatedFeeling(request.nourishmentFeelingId(), request.feelingDirection(), userId);
        ExperimentTaskCard created = new ExperimentTaskCard(
                experiment, feeling, normalizedTitle(request.title()), normalizedDescription(request.description()),
                request.feelingDirection());
        return response(tasks.saveAndFlush(created));
    }

    @Transactional
    public ExperimentTaskResponse update(Long id, ExperimentTaskRequests.Update request) {
        Long userId = owner();
        ExperimentTaskCard task = locked(id, userId);
        requireVersion(task, request.expectedVersion());
        NourishmentFeeling feeling;
        if (task.getNourishmentFeeling() != null
                && task.getNourishmentFeeling().getId().equals(request.nourishmentFeelingId())) {
            feeling = task.getNourishmentFeeling();
        } else {
            feeling = selectableFeeling(request.nourishmentFeelingId(), userId);
        }
        validateFeelingPair(feeling, request.feelingDirection());
        task.update(feeling, normalizedTitle(request.title()), normalizedDescription(request.description()),
                request.feelingDirection());
        tasks.flush();
        return response(task);
    }

    @Transactional
    public ExperimentTaskResponse changeStatus(Long id, ExperimentTaskRequests.Status request) {
        ExperimentTaskCard task = locked(id, owner());
        requireVersion(task, request.expectedVersion());
        task.changeStatus(request.status());
        tasks.flush();
        return response(task);
    }

    @Transactional
    public void delete(Long id) {
        ExperimentTaskCard task = tasks.findByIdAndExperimentUserId(id, owner())
                .orElseThrow(this::missing);
        tasks.delete(task);
        tasks.flush();
    }

    @Transactional
    public ExperimentTaskResponse feedback(Long id, ExperimentTaskRequests.Feedback request) {
        ExperimentTaskCard task = locked(id, owner());
        if (task.getStatus() != ExperimentTaskStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "只有啟用中的研究問題可以回饋");
        }
        if (task.getExperiment().isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "封存實驗的研究問題不可回饋");
        }
        if (task.getNourishmentFeeling() == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "未設定滋養感受的研究問題不可回饋");
        }
        if (request.previousOutcome() == null) {
            task.recordFeedback(request.outcome());
        } else {
            requireVersion(task, request.expectedVersion());
            if (!task.replaceFeedback(request.previousOutcome(), request.outcome())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "目前沒有可修正的回饋");
            }
        }
        tasks.flush();
        return response(task);
    }

    @Transactional
    public ExperimentTaskResponse undoFeedback(Long id, ExperimentTaskRequests.UndoFeedback request) {
        ExperimentTaskCard task = locked(id, owner());
        requireVersion(task, request.expectedVersion());
        if (!task.undoFeedback(request.outcome())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "目前沒有可復原的回饋");
        }
        tasks.flush();
        return response(task);
    }

    @Transactional(readOnly = true)
    public ExperimentTaskCard resolveRecordSource(Long id, Long experimentId, Long userId) {
        return tasks.findByIdAndExperimentIdAndExperimentUserId(id, experimentId, userId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "來源研究問題不存在或不屬於目前實驗"));
    }

    @Transactional(readOnly = true)
    public ExperimentTaskCard getOwnedTask(Long id) {
        return tasks.findByIdAndExperimentUserId(id, owner()).orElseThrow(this::missing);
    }

    private PageResponse<ExperimentTaskResponse> pageResponse(
            org.springframework.data.domain.Page<ExperimentTaskCard> result, int page, int size) {
        var taskIds = result.getContent().stream().map(ExperimentTaskCard::getId).toList();
        var recordCounts = taskIds.isEmpty()
                ? java.util.Map.<Long, Long>of()
                : records.countByLinkedTaskCardIds(taskIds).stream()
                        .collect(java.util.stream.Collectors.toMap(ExperimentRecordRepository.TaskRecordCount::getTaskId,
                                ExperimentRecordRepository.TaskRecordCount::getRecordCount));
        return new PageResponse<>(result.getContent().stream().map(task -> ExperimentTaskResponse.from(task,
                recordCounts.getOrDefault(task.getId(), 0L))).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    private ExperimentTaskResponse response(ExperimentTaskCard task) {
        return ExperimentTaskResponse.from(task, records.countByLinkedTaskCardId(task.getId()));
    }

    private PageRequest pageRequest(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")));
    }

    private ExperimentTaskStatus statusFilter(String status) {
        if (status == null || status.isBlank() || "ACTIVE".equalsIgnoreCase(status)) {
            return ExperimentTaskStatus.ACTIVE;
        }
        if ("ALL".equalsIgnoreCase(status)) return null;
        try {
            return ExperimentTaskStatus.valueOf(status.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未知的研究問題狀態");
        }
    }

    private Experiment ownedExperiment(Long id, Long userId) {
        return experiments.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到實驗"));
    }

    private NourishmentFeeling selectableFeeling(Long id, Long userId) {
        if (id == null) return null;
        NourishmentFeeling feeling = feelings.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "滋養感受不存在"));
        if (feeling.isArchived()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "封存中的滋養感受不可用於新研究問題");
        }
        return feeling;
    }

    private NourishmentFeeling validatedFeeling(Long id, ExperimentFeelingDirection direction, Long userId) {
        NourishmentFeeling feeling = selectableFeeling(id, userId);
        validateFeelingPair(feeling, direction);
        return feeling;
    }

    private void validateFeelingPair(NourishmentFeeling feeling, ExperimentFeelingDirection direction) {
        if (feeling == null && direction != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "未選擇期待感受時不可設定感受方向");
        }
        if (feeling != null && direction == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "選擇期待感受後必須設定感受方向");
        }
    }

    private ExperimentTaskCard locked(Long id, Long userId) {
        return tasks.lockOwned(id, userId).orElseThrow(this::missing);
    }

    private void requireVersion(ExperimentTaskCard task, Long expectedVersion) {
        if (expectedVersion == null || expectedVersion != task.getVersion()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "研究問題已有較新的內容，請重新載入");
        }
    }

    private String normalizedTitle(String title) {
        String normalized = title == null ? "" : title.trim();
        if (normalized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "研究問題不可空白");
        }
        return normalized;
    }

    private String normalizedDescription(String description) {
        if (description == null || description.isBlank()) return null;
        return description.trim();
    }

    private Long owner() {
        Long userId = SecurityUtil.getCurrentUserId();
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "尚未登入");
        return userId;
    }

    private ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到研究問題");
    }
}
