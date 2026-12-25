package com.echogallery.thinking;

import java.time.ZonedDateTime;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.query.QueryUtils;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ThinkingIssueSummaryRepositoryImpl implements ThinkingIssueSummaryRepository {
    private final EntityManager em;

    @Override
    public Page<ThinkingResponses.Issue> findSummaries(Specification<ThinkingIssue> specification, Pageable pageable) {
        var cb = em.getCriteriaBuilder();
        var query = cb.createTupleQuery();
        var issue = query.from(ThinkingIssue.class);
        var domain = issue.join("domain", JoinType.LEFT);
        var predicate = specification.toPredicate(issue, query, cb);
        if (predicate != null) query.where(predicate);
        if (pageable.getSort().isSorted()) query.orderBy(QueryUtils.toOrders(pageable.getSort(), issue, cb));
        // 只選必要欄位；本文僅在資料庫判斷是否為空，不將長文載入 Java entity。
        query.multiselect(issue.get("id").alias("id"), issue.get("title").alias("title"),
                preview(cb, issue.get("description"), 300).alias("description"),
                preview(cb, issue.get("currentFocus"), 400).alias("currentFocus"),
                preview(cb, issue.get("nextStep"), 400).alias("nextStep"),
                preview(cb, issue.get("conclusion"), 300).alias("conclusion"),
                issue.get("status").alias("status"), domain.get("id").alias("domainId"), domain.get("name").alias("domainName"),
                preview(cb, issue.get("latestText"), 600).alias("latestPreview"),
                issue.get("latestCreatedAt").alias("latestCreatedAt"), issue.get("latestEditedAt").alias("latestEditedAt"),
                cb.greaterThan(cb.length(issue.get("historyText")), 0).alias("hasHistory"),
                issue.get("recordCount").alias("recordCount"), issue.get("infoVersion").alias("infoVersion"),
                issue.get("contentVersion").alias("contentVersion"), issue.get("counterVersion").alias("counterVersion"),
                issue.get("materialsVersion").alias("materialsVersion"), issue.get("rowVersion").alias("rowVersion"),
                issue.get("createdAt").alias("createdAt"), issue.get("updatedAt").alias("updatedAt"));
        var items = em.createQuery(query).setFirstResult(Math.toIntExact(pageable.getOffset()))
                .setMaxResults(pageable.getPageSize()).getResultList().stream().map(this::view).toList();

        var countQuery = cb.createQuery(Long.class);
        var countRoot = countQuery.from(ThinkingIssue.class);
        var countPredicate = specification.toPredicate(countRoot, countQuery, cb);
        if (countPredicate != null) countQuery.where(countPredicate);
        countQuery.select(cb.count(countRoot));
        return new PageImpl<>(items, pageable, em.createQuery(countQuery).getSingleResult());
    }

    private Expression<String> preview(CriteriaBuilder cb, Expression<String> field, int limit) {
        var value = cb.coalesce(field, "");
        return cb.<String>selectCase().when(cb.greaterThan(cb.length(value), limit),
                cb.concat(cb.substring(value, 1, limit), "…")).otherwise(value);
    }

    private ThinkingResponses.Issue view(Tuple row) {
        Long domainId = row.get("domainId", Long.class);
        return new ThinkingResponses.Issue(row.get("id", Long.class), row.get("title", String.class),
                row.get("description", String.class), row.get("currentFocus", String.class),
                row.get("nextStep", String.class), row.get("conclusion", String.class), row.get("status", ThinkingStatus.class),
                domainId == null ? null : new ThinkingResponses.DomainRef(domainId, row.get("domainName", String.class)),
                row.get("latestPreview", String.class), null,
                row.get("latestCreatedAt", ZonedDateTime.class), row.get("latestEditedAt", ZonedDateTime.class),
                row.get("hasHistory", Boolean.class), row.get("recordCount", Long.class), row.get("infoVersion", Long.class),
                row.get("contentVersion", Long.class), row.get("counterVersion", Long.class), row.get("materialsVersion", Long.class),
                row.get("rowVersion", Long.class), row.get("createdAt", ZonedDateTime.class), row.get("updatedAt", ZonedDateTime.class));
    }
}
