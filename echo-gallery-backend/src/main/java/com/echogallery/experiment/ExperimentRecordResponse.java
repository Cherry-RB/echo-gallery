package com.echogallery.experiment;

import java.time.LocalDate;
import java.time.ZonedDateTime;

/** API 回傳的完整探索紀錄，保留可選關聯研究問題。 */
public record ExperimentRecordResponse(
        Long id, String title, String content, LocalDate recordedOn,
        boolean understandingNode, boolean methodCandidate, ExperimentRecordDraft.Highlight highlight,
        long version, ZonedDateTime createdAt, ZonedDateTime updatedAt,
        java.util.List<ExperimentOrganizationResponses.Topic> topics,
        LinkedTaskCard linkedTaskCard, LinkedTemplate linkedTemplate) {

    public record LinkedTemplate(Long id, String method, boolean archived) {
        static LinkedTemplate from(ExperimentTemplate template) { return template == null ? null : new LinkedTemplate(template.getId(), template.getMethod(), template.isArchived()); }
    }

    public record LinkedTaskCard(
            Long id, String title, String nourishmentFeelingName,
            NourishmentFeelingColor nourishmentFeelingColor,
            ExperimentFeelingDirection feelingDirection) {

        static LinkedTaskCard from(ExperimentTaskCard task) {
            if (task == null) return null;
            return new LinkedTaskCard(task.getId(), task.getTitle(),
                    task.getNourishmentFeeling() == null ? null : task.getNourishmentFeeling().getName(),
                    task.getNourishmentFeeling() == null ? null : task.getNourishmentFeeling().getColorKey(),
                    task.getFeelingDirection());
        }
    }

    static ExperimentRecordResponse from(ExperimentRecord record) {
        return from(record, java.util.List.of());
    }

    static ExperimentRecordResponse from(ExperimentRecord record, java.util.List<ExperimentOrganizationResponses.Topic> topics) {
        return new ExperimentRecordResponse(record.getId(), record.getTitle(), record.getContent(),
                record.getRecordedOn(), record.isUnderstandingNode(),
                record.isMethodCandidate(), record.getHighlight(), record.getVersion(), record.getCreatedAt(),
                record.getUpdatedAt(), topics, LinkedTaskCard.from(record.getLinkedTaskCard()), LinkedTemplate.from(record.getLinkedTemplate()));
    }
}
