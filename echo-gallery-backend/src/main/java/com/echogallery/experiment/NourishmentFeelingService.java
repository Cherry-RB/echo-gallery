package com.echogallery.experiment;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.user.User;
import com.echogallery.user.UserRepository;
import com.echogallery.util.SecurityUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NourishmentFeelingService {

    private final NourishmentFeelingRepository feelings;
    private final ExperimentTaskRepository tasks;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<NourishmentFeelingResponse> list(String archived) {
        return responses(feelings.findAllByOwner(owner(), archivedFilter(archived)));
    }

    @Transactional
    public NourishmentFeelingResponse create(NourishmentFeelingRequests.Upsert request) {
        Long userId = owner();
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "使用者不存在"));
        NourishmentFeeling feeling = new NourishmentFeeling(
                user, normalizedName(request.name()), normalizedDescription(request.description()),
                request.colorKey(), feelings.maxDisplayOrderByUserId(userId) + 1);
        try {
            return NourishmentFeelingResponse.from(feelings.saveAndFlush(feeling), 0);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有相同名稱的滋養感受");
        }
    }

    @Transactional
    public NourishmentFeelingResponse update(Long id, NourishmentFeelingRequests.Upsert request) {
        NourishmentFeeling feeling = owned(id, owner());
        feeling.update(normalizedName(request.name()), normalizedDescription(request.description()), request.colorKey());
        try {
            feelings.flush();
            return NourishmentFeelingResponse.from(feeling, taskCount(id));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "已有相同名稱的滋養感受");
        }
    }

    @Transactional
    public List<NourishmentFeelingResponse> reorder(NourishmentFeelingRequests.Order request) {
        Long userId = owner();
        List<NourishmentFeeling> current = feelings.findAllByOwner(userId, null);
        List<Long> requested = request.feelingIds().stream().distinct().toList();
        var currentIds = current.stream().map(NourishmentFeeling::getId).collect(java.util.stream.Collectors.toSet());
        if (requested.size() != current.size() || !currentIds.equals(new HashSet<>(requested))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "排序內容必須包含全部滋養感受且不可重複");
        }
        Map<Long, NourishmentFeeling> byId = current.stream()
                .collect(java.util.stream.Collectors.toMap(NourishmentFeeling::getId, value -> value));
        for (int index = 0; index < requested.size(); index++) {
            byId.get(requested.get(index)).setDisplayOrder(index + 1);
        }
        feelings.flush();
        return responses(feelings.findAllByOwner(userId, null));
    }

    @Transactional
    public NourishmentFeelingResponse setArchived(Long id, boolean archived) {
        NourishmentFeeling feeling = owned(id, owner());
        feeling.setArchived(archived);
        feelings.flush();
        return NourishmentFeelingResponse.from(feeling, taskCount(id));
    }

    @Transactional
    public void clearOwner(Long userId) {
        List<NourishmentFeeling> current = feelings.findAllByOwner(userId, null);
        feelings.deleteAll(current);
        feelings.flush();
    }

    private List<NourishmentFeelingResponse> responses(List<NourishmentFeeling> values) {
        if (values.isEmpty()) return List.of();
        Map<Long, Long> counts = new HashMap<>();
        tasks.countByFeelingIds(values.stream().map(NourishmentFeeling::getId).toList())
                .forEach(value -> counts.put(value.getFeelingId(), value.getTaskCount()));
        return values.stream().map(value -> NourishmentFeelingResponse.from(
                value, counts.getOrDefault(value.getId(), 0L))).toList();
    }

    private long taskCount(Long id) {
        return tasks.countByFeelingIds(List.of(id)).stream().findFirst()
                .map(ExperimentTaskRepository.FeelingTaskCount::getTaskCount).orElse(0L);
    }

    private NourishmentFeeling owned(Long id, Long userId) {
        return feelings.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到滋養感受"));
    }

    private Boolean archivedFilter(String archived) {
        if ("all".equalsIgnoreCase(archived)) return null;
        if ("true".equalsIgnoreCase(archived)) return true;
        if ("false".equalsIgnoreCase(archived)) return false;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "archived 必須是 true、false 或 all");
    }

    private String normalizedName(String name) {
        String normalized = name == null ? "" : name.trim();
        if (normalized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "滋養感受名稱不可空白");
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
}
