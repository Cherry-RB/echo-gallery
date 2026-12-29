package com.echogallery.card;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.jpa.domain.Specification;

import com.echogallery.tag.Tag;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

final class CardSearchSpecifications {

    private CardSearchSpecifications() {
    }

    static Specification<Card> from(Long userId, CardSearchRequest request, ZonedDateTime startOfToday) {
        List<Long> tagIds = request.getTagIds().stream().distinct().toList();
        String title = request.getTitle() == null ? null : request.getTitle().trim();

        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("user").get("id"), userId));

            if (request.getArchiveStatus() == CardSearchArchiveStatus.ACTIVE) {
                predicates.add(criteriaBuilder.isFalse(root.get("isArchived")));
            } else if (request.getArchiveStatus() == CardSearchArchiveStatus.ARCHIVED) {
                predicates.add(criteriaBuilder.isTrue(root.get("isArchived")));
            }
            if (request.getRecurrenceStatus() == CardSearchRecurrenceStatus.ACTIVE) {
                predicates.add(criteriaBuilder.isNotNull(root.get("intervalDays")));
                predicates.add(criteriaBuilder.isNotNull(root.get("nextShowAt")));
            } else if (request.getRecurrenceStatus() == CardSearchRecurrenceStatus.PAUSED) {
                predicates.add(criteriaBuilder.isNull(root.get("intervalDays")));
                predicates.add(criteriaBuilder.isNull(root.get("nextShowAt")));
            }
            if (request.getMinIntervalDays() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("intervalDays"), request.getMinIntervalDays()));
            }
            if (request.getMaxIntervalDays() != null) {
                predicates.add(criteriaBuilder.lessThanOrEqualTo(
                        root.get("intervalDays"), request.getMaxIntervalDays()));
            }
            if (request.getId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("id"), request.getId()));
            }
            if (title != null && !title.isEmpty()) {
                String escapedTitle = title.toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_");
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(root.get("title")),
                        "%" + escapedTitle + "%",
                        '\\'));
            }
            if (request.getNeedsProcessing() != null) {
                predicates.add(criteriaBuilder.equal(root.get("needsProcessing"), request.getNeedsProcessing()));
            }
            if (request.getMinSnoozeCount() != null) {
                predicates.add(criteriaBuilder.ge(root.get("snoozeCount"), request.getMinSnoozeCount()));
            }
            if (request.getMaxSnoozeCount() != null) {
                predicates.add(criteriaBuilder.le(root.get("snoozeCount"), request.getMaxSnoozeCount()));
            }
            if (request.isNeverReviewed()) {
                predicates.add(criteriaBuilder.isNull(root.get("lastOpenAt")));
            }
            if (request.isScheduleIssue()) {
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.and(criteriaBuilder.isNull(root.get("intervalDays")), criteriaBuilder.isNotNull(root.get("nextShowAt"))),
                        criteriaBuilder.and(criteriaBuilder.isNotNull(root.get("intervalDays")), criteriaBuilder.isNull(root.get("nextShowAt")))));
            }
            // 與回流概況採用相同的日界線及集合定義，今日已提供的卡片也保留在範圍內。
            if (request.isTodayReturnPool()) {
                ZonedDateTime tomorrow = startOfToday.plusDays(1);
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.and(criteriaBuilder.greaterThanOrEqualTo(root.get("lastOfferedAt"), startOfToday),
                                criteriaBuilder.lessThan(root.get("lastOfferedAt"), tomorrow)),
                        criteriaBuilder.and(criteriaBuilder.lessThan(root.get("nextShowAt"), tomorrow),
                                criteriaBuilder.or(criteriaBuilder.isNull(root.get("lastOfferedAt")),
                                        criteriaBuilder.lessThan(root.get("lastOfferedAt"), startOfToday)))));
            }
            if (request.getForecastDate() != null) {
                ZonedDateTime start = request.getForecastDate().atStartOfDay(startOfToday.getZone());
                predicates.add(criteriaBuilder.isNotNull(root.get("intervalDays")));
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(root.get("nextShowAt"), start));
                predicates.add(criteriaBuilder.lessThan(root.get("nextShowAt"), start.plusDays(1)));
            }
            if (!tagIds.isEmpty()) {
                predicates.add(request.getTagMode() == CardSearchTagMode.AND
                        ? hasAllTags(root, query.subquery(Long.class), criteriaBuilder, tagIds)
                        : hasAnyTag(root, query.subquery(Integer.class), criteriaBuilder, tagIds));
            }

            if (!Long.class.equals(query.getResultType()) && !long.class.equals(query.getResultType())) {
                query.orderBy(buildOrders(root, criteriaBuilder, request));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    static Specification<Card> withTags(
            Long userId,
            List<Long> requestedTagIds,
            CardSearchTagMode tagMode,
            boolean archived,
            Integer snoozeThreshold) {
        List<Long> tagIds = requestedTagIds.stream().distinct().toList();
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("user").get("id"), userId));
            predicates.add(archived
                    ? criteriaBuilder.isTrue(root.get("isArchived"))
                    : criteriaBuilder.isFalse(root.get("isArchived")));
            if (snoozeThreshold != null) {
                predicates.add(criteriaBuilder.greaterThan(root.get("snoozeCount"), snoozeThreshold));
            }
            if (tagIds.isEmpty()) {
                predicates.add(criteriaBuilder.disjunction());
            } else {
                predicates.add(tagMode == CardSearchTagMode.AND
                        ? hasAllTags(root, query.subquery(Long.class), criteriaBuilder, tagIds)
                        : hasAnyTag(root, query.subquery(Integer.class), criteriaBuilder, tagIds));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static Predicate hasAnyTag(
            Root<Card> root,
            Subquery<Integer> subquery,
            jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder,
            List<Long> tagIds) {
        Root<Card> subCard = subquery.from(Card.class);
        Join<Card, Tag> tag = subCard.join("tags");
        subquery.select(criteriaBuilder.literal(1));
        subquery.where(
                criteriaBuilder.equal(subCard.get("id"), root.get("id")),
                tag.get("id").in(tagIds));
        return criteriaBuilder.exists(subquery);
    }

    private static Predicate hasAllTags(
            Root<Card> root,
            Subquery<Long> subquery,
            jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder,
            List<Long> tagIds) {
        Root<Card> subCard = subquery.from(Card.class);
        Join<Card, Tag> tag = subCard.join("tags");
        subquery.select(criteriaBuilder.countDistinct(tag.get("id")));
        subquery.where(
                criteriaBuilder.equal(subCard.get("id"), root.get("id")),
                tag.get("id").in(tagIds));
        return criteriaBuilder.equal(subquery, (long) tagIds.size());
    }

    private static List<Order> buildOrders(
            Root<Card> root,
            jakarta.persistence.criteria.CriteriaBuilder criteriaBuilder,
            CardSearchRequest request) {
        String property = switch (request.getSortBy()) {
            case UPDATED_AT -> "updatedAt";
            case CREATED_AT -> "createdAt";
            case NEXT_SHOW_AT -> "nextShowAt";
            case ID -> "id";
        };
        boolean ascending = request.getDirection() == CardSearchDirection.ASC;
        List<Order> orders = new ArrayList<>();
        if (request.getSortBy() == CardSearchSortBy.NEXT_SHOW_AT) {
            orders.add(criteriaBuilder.asc(criteriaBuilder.selectCase()
                    .when(criteriaBuilder.isNull(root.get(property)), 1)
                    .otherwise(0)));
        }
        orders.add(ascending ? criteriaBuilder.asc(root.get(property)) : criteriaBuilder.desc(root.get(property)));
        if (request.getSortBy() != CardSearchSortBy.ID) {
            orders.add(ascending ? criteriaBuilder.asc(root.get("id")) : criteriaBuilder.desc(root.get("id")));
        }
        return orders;
    }
}
