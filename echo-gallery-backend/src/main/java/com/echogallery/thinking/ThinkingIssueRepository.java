package com.echogallery.thinking;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.*;

public interface ThinkingIssueRepository extends JpaRepository<ThinkingIssue, Long>, JpaSpecificationExecutor<ThinkingIssue>, ThinkingIssueSummaryRepository {
    @Override
    @EntityGraph(attributePaths = "domain")
    Page<ThinkingIssue> findAll(Specification<ThinkingIssue> specification, Pageable pageable);
    Optional<ThinkingIssue> findByIdAndUserId(Long id, Long userId);
    Optional<ThinkingIssue> findByUserIdAndCreateRequestId(Long userId, UUID requestId);
    List<ThinkingIssue> findByDomainIdAndUserId(Long domainId, Long userId);
    List<ThinkingIssue> findByUserId(Long userId);
}
