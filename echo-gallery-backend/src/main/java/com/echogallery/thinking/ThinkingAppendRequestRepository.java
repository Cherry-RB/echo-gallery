package com.echogallery.thinking;

import java.time.ZonedDateTime;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ThinkingAppendRequestRepository extends JpaRepository<ThinkingAppendRequest, Long> {
    Optional<ThinkingAppendRequest> findByIssueIdAndRequestId(Long issueId, UUID requestId);
    long countByIssueUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Long userId, ZonedDateTime start, ZonedDateTime end);
}
