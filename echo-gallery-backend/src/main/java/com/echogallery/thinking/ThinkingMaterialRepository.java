package com.echogallery.thinking;

import java.time.ZonedDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ThinkingMaterialRepository extends JpaRepository<ThinkingMaterial, Long> {
    List<ThinkingMaterial> findByIssueIdOrderByIdAsc(Long issueId);
    List<ThinkingMaterial> findByIssueUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtDescIdDesc(
            Long userId, ZonedDateTime start, ZonedDateTime end);
}
