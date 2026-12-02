package com.echogallery.experiment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface ExperimentTaskRepository extends JpaRepository<ExperimentTaskCard, Long> {

    @EntityGraph(attributePaths = { "experiment", "nourishmentFeeling" })
    @Query(value = "select task from ExperimentTaskCard task left join task.nourishmentFeeling feeling "
            + "where task.experiment.user.id = :userId and task.experiment.isArchived = false "
            + "and (:experimentId is null or task.experiment.id = :experimentId) "
            + "and (:feelingId is null or feeling.id = :feelingId) "
            + "and (:status is null or task.status = :status)",
            countQuery = "select count(task) from ExperimentTaskCard task "
                    + "where task.experiment.user.id = :userId and task.experiment.isArchived = false "
                    + "and (:experimentId is null or task.experiment.id = :experimentId) "
                    + "and (:feelingId is null or task.nourishmentFeeling.id = :feelingId) "
                    + "and (:status is null or task.status = :status)")
    Page<ExperimentTaskCard> searchGlobal(
            @Param("userId") Long userId,
            @Param("experimentId") Long experimentId,
            @Param("feelingId") Long feelingId,
            @Param("status") ExperimentTaskStatus status,
            Pageable pageable);

    @EntityGraph(attributePaths = { "experiment", "nourishmentFeeling" })
    @Query(value = "select task from ExperimentTaskCard task left join task.nourishmentFeeling feeling "
            + "where task.experiment.id = :experimentId and task.experiment.user.id = :userId "
            + "and (:feelingId is null or feeling.id = :feelingId) "
            + "and (:status is null or task.status = :status)",
            countQuery = "select count(task) from ExperimentTaskCard task "
                    + "where task.experiment.id = :experimentId and task.experiment.user.id = :userId "
                    + "and (:feelingId is null or task.nourishmentFeeling.id = :feelingId) "
                    + "and (:status is null or task.status = :status)")
    Page<ExperimentTaskCard> searchByExperiment(
            @Param("experimentId") Long experimentId,
            @Param("userId") Long userId,
            @Param("feelingId") Long feelingId,
            @Param("status") ExperimentTaskStatus status,
            Pageable pageable);

    @EntityGraph(attributePaths = { "experiment", "nourishmentFeeling" })
    Optional<ExperimentTaskCard> findByIdAndExperimentUserId(Long id, Long userId);

    @EntityGraph(attributePaths = { "experiment", "nourishmentFeeling" })
    Optional<ExperimentTaskCard> findByIdAndExperimentIdAndExperimentUserId(
            Long id, Long experimentId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select task from ExperimentTaskCard task "
            + "where task.id = :id and task.experiment.user.id = :userId")
    Optional<ExperimentTaskCard> lockOwned(@Param("id") Long id, @Param("userId") Long userId);

    interface FeelingTaskCount {
        Long getFeelingId();

        Long getTaskCount();
    }

    @Query("select task.nourishmentFeeling.id as feelingId, count(task.id) as taskCount "
            + "from ExperimentTaskCard task where task.nourishmentFeeling.id in :feelingIds "
            + "group by task.nourishmentFeeling.id")
    List<FeelingTaskCount> countByFeelingIds(@Param("feelingIds") Collection<Long> feelingIds);
}
