package com.echogallery.experiment;

import java.util.Optional;
import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ExperimentRecordRepository extends JpaRepository<ExperimentRecord, Long>,
        JpaSpecificationExecutor<ExperimentRecord> {
    @Override
    @EntityGraph(attributePaths = { "linkedTaskCard", "linkedTaskCard.nourishmentFeeling", "linkedTemplate" })
    Page<ExperimentRecord> findAll(Specification<ExperimentRecord> specification, Pageable pageable);
    Optional<ExperimentRecord> findByExperimentIdAndCreateRequestId(Long experimentId, UUID requestId);

    Optional<ExperimentRecord> findByIdAndExperimentIdAndExperimentUserId(Long id, Long experimentId, Long userId);

    Page<ExperimentRecord> findByExperimentIdAndExperimentUserId(Long experimentId, Long userId, Pageable pageable);

    Page<ExperimentRecord> findByLinkedTaskCardIdAndExperimentUserIdOrderByRecordedOnDescIdDesc(
            Long linkedTaskCardId, Long userId, Pageable pageable);

    java.util.List<ExperimentRecord> findByExperimentIdInOrderByRecordedOnDescIdDesc(Collection<Long> experimentIds);

    interface RecordCount { Long getExperimentId(); Long getRecordCount(); }

    interface TaskRecordCount { Long getTaskId(); Long getRecordCount(); }
    interface TemplateRecordCount { Long getTemplateId(); Long getRecordCount(); }

    @Query("select r.linkedTemplate.id as templateId, count(r) as recordCount from ExperimentRecord r where r.linkedTemplate.id in :ids group by r.linkedTemplate.id")
    java.util.List<TemplateRecordCount> countByTemplateIds(@Param("ids") Collection<Long> ids);
    long countByLinkedTemplateId(Long id);

    @Query("select r.experiment.id as experimentId, count(r) as recordCount from ExperimentRecord r where r.experiment.id in :ids group by r.experiment.id")
    java.util.List<RecordCount> countByExperimentIds(@Param("ids") Collection<Long> ids);

    @Query("select r.linkedTaskCard.id as taskId, count(r) as recordCount from ExperimentRecord r "
            + "where r.linkedTaskCard.id in :taskIds group by r.linkedTaskCard.id")
    java.util.List<TaskRecordCount> countByLinkedTaskCardIds(@Param("taskIds") Collection<Long> taskIds);

    long countByLinkedTaskCardId(Long linkedTaskCardId);

    long countByExperimentId(Long experimentId);

    long countByExperimentUserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(Long userId,
            java.time.ZonedDateTime start, java.time.ZonedDateTime end);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ExperimentRecord r where r.id = :id and r.experiment.id = :experimentId and r.experiment.user.id = :userId")
    Optional<ExperimentRecord> lockOwned(@Param("id") Long id, @Param("experimentId") Long experimentId,
            @Param("userId") Long userId);
}
