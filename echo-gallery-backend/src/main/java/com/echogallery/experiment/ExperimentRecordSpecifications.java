package com.echogallery.experiment;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import jakarta.persistence.criteria.Predicate;

final class ExperimentRecordSpecifications {
    private ExperimentRecordSpecifications() {
    }

    static Specification<ExperimentRecord> search(Long experimentId, Long userId, String keyword,
            Boolean understandingNode, Boolean methodCandidate, ExperimentRecordDraft.Highlight highlight,
            LocalDate dateFrom, LocalDate dateTo, Collection<Long> topicIds, String topicMatch,
            Boolean unclassified, Long linkedTaskCardId, Boolean unlinkedTask, Long linkedTemplateId) {
        return (root, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(builder.equal(root.get("experiment").get("id"), experimentId));
            predicates.add(builder.equal(root.get("experiment").get("user").get("id"), userId));
            if (linkedTemplateId != null) predicates.add(builder.equal(root.get("linkedTemplate").get("id"), linkedTemplateId));

            if (linkedTaskCardId != null) {
                predicates.add(builder.equal(root.get("linkedTaskCard").get("id"), linkedTaskCardId));
            } else if (Boolean.TRUE.equals(unlinkedTask)) {
                predicates.add(builder.isNull(root.get("linkedTaskCard")));
            }

            if (keyword != null && !keyword.isBlank()) {
                String pattern = "%" + keyword.toLowerCase(Locale.ROOT) + "%";
                predicates.add(builder.or(
                        builder.like(builder.lower(builder.coalesce(root.get("title"), "")), pattern),
                        builder.like(builder.lower(builder.coalesce(root.get("content"), "")), pattern)));
            }
            if (understandingNode != null) {
                predicates.add(builder.equal(root.get("understandingNode"), understandingNode));
            }
            if (methodCandidate != null) {
                predicates.add(builder.equal(root.get("methodCandidate"), methodCandidate));
            }
            if (highlight != null) {
                predicates.add(builder.equal(root.get("highlight"), highlight));
            }
            if (dateFrom != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("recordedOn"), dateFrom));
            }
            if (dateTo != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("recordedOn"), dateTo));
            }
            if (topicIds != null && !topicIds.isEmpty()) {
                var topicQuery = query.subquery(Long.class);
                var topicLink = topicQuery.from(ExperimentRecordTopic.class);
                topicQuery.select(builder.countDistinct(topicLink.get("topic").get("id")))
                        .where(builder.equal(topicLink.get("record").get("id"), root.get("id")),
                                topicLink.get("topic").get("id").in(topicIds));
                if ("ALL".equalsIgnoreCase(topicMatch)) {
                    predicates.add(builder.equal(topicQuery, (long) topicIds.size()));
                } else {
                    predicates.add(builder.greaterThan(topicQuery, 0L));
                }
            }
            if (Boolean.TRUE.equals(unclassified)) {
                var classifiedQuery = query.subquery(Long.class);
                var topicLink = classifiedQuery.from(ExperimentRecordTopic.class);
                classifiedQuery.select(builder.literal(1L))
                        .where(builder.equal(topicLink.get("record").get("id"), root.get("id")));
                predicates.add(builder.not(builder.exists(classifiedQuery)));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
