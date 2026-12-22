package com.echogallery.experiment;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.echogallery.material.MaterialLinkValidator;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ExperimentRecordReferenceService {
    private final ExperimentRecordRepository records;
    private final ExperimentRecordReferenceRepository references;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<ExperimentRecordReferenceResponse> list(Long experimentId, Long recordId) {
        owned(experimentId, recordId);
        return references.findByRecordIdOrderByIdAsc(recordId).stream().map(ExperimentRecordReferenceResponse::from).toList();
    }

    // 由父紀錄交易保存素材；保留既有項目 ID 與建立時間，null 表示保留原清單。
    @Transactional
    public void replace(Long experimentId, Long recordId, List<ExperimentRecordReferenceRequest> requested) {
        if (requested == null) return;
        if (requested.size() > 50) throw bad("每筆探索紀錄最多 50 筆素材");
        var record = owned(experimentId, recordId);
        var existing = references.findByRecordIdOrderByIdAsc(recordId).stream()
                .collect(Collectors.toMap(ExperimentRecordReference::getId, Function.identity()));
        var retained = new HashSet<Long>();
        for (var request : requested) {
            if (request == null) throw bad("素材不得為空");
            ExperimentRecordReference reference;
            if (request.id() == null) {
                reference = new ExperimentRecordReference();
                reference.setRecord(record);
                reference.setCreatedAt(ZonedDateTime.now(clock));
            } else {
                if (!retained.add(request.id())) throw bad("素材 ID 不得重複");
                reference = existing.get(request.id());
                if (reference == null) throw bad("素材不屬於這筆探索紀錄");
            }
            var material = MaterialLinkValidator.required(request.material());
            reference.setUrl(material.url());
            reference.setLabel(material.label());
            reference.setNote(material.note());
            references.save(reference);
        }
        references.deleteAll(existing.values().stream().filter(item -> !retained.contains(item.getId())).toList());
    }

    private ExperimentRecord owned(Long experimentId, Long recordId) {
        Long owner = SecurityUtil.getCurrentUserId();
        if (owner == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "尚未登入");
        return records.findByIdAndExperimentIdAndExperimentUserId(recordId, experimentId, owner)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到指定的探索紀錄"));
    }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
