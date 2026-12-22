package com.echogallery.experiment;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

/** 探索紀錄的新增與更新輸入；標題或內容至少一項由服務統一驗證。 */
public record ExperimentRecordRequest(
        @Size(max = ExperimentRecordText.TITLE_LIMIT) String title,
        @Size(max = ExperimentRecordText.CONTENT_LIMIT) String content,
        @NotNull LocalDate recordedOn,
        boolean understandingNode,
        boolean methodCandidate,
        ExperimentRecordDraft.Highlight highlight,
        @Size(max = 50) List<Long> topicIds,
        Long linkedTaskCardId,
        @Size(max = 50) List<@NotNull @Valid ExperimentRecordReferenceRequest> references,
        UUID requestId,
        Long expectedVersion,
        Long linkedTemplateId,
        Boolean clearLinkedTemplate) {

    ExperimentRecordDraft draft() {
        return new ExperimentRecordDraft(new ExperimentRecordText(title, content), recordedOn,
                understandingNode, methodCandidate, highlight);
    }
}
