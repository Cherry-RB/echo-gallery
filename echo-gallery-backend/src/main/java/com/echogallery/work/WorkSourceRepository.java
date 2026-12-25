package com.echogallery.work;

import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface WorkSourceRepository extends JpaRepository<WorkSource, Long> {
    @EntityGraph(attributePaths = {"issue", "issue.domain"})
    List<WorkSource> findByWorkIdOrderByIdDesc(Long workId);
    boolean existsByWorkIdAndIssueId(Long workId, Long issueId);
    List<WorkSource> findByWorkUserId(Long owner);
    boolean existsByIssueId(Long issueId);
    List<WorkSource> findByIssueIdAndWorkUserId(Long issueId, Long userId);
    @EntityGraph(attributePaths = {"work"})
    @Query("select s from WorkSource s where s.work.user.id = :owner and s.issue.id in :records")
    List<WorkSource> issueUsages(@Param("owner") Long owner, @Param("records") List<Long> records);
    @Modifying @Query("delete from WorkSource s where s.work.user.id = :owner")
    void deleteOwner(@Param("owner") Long owner);
}
