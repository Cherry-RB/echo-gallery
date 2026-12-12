package com.echogallery.experiment;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface ExperimentTemplateRepository extends JpaRepository<ExperimentTemplate, Long> {
    @EntityGraph(attributePaths = "experiment")
    @Query("select t from ExperimentTemplate t where t.experiment.user.id = :owner and t.archived = :archived and (:experimentId is null or t.experiment.id = :experimentId) and (:keyword = '' or lower(t.method) like lower(concat('%', :keyword, '%'))) order by t.pinned desc, t.updatedAt desc, t.id desc")
    Page<ExperimentTemplate> search(@Param("owner") Long owner, @Param("archived") boolean archived, @Param("experimentId") Long experimentId, @Param("keyword") String keyword, Pageable pageable);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from ExperimentTemplate t where t.id = :id and t.experiment.user.id = :owner")
    Optional<ExperimentTemplate> lockOwned(@Param("id") Long id, @Param("owner") Long owner);
    Optional<ExperimentTemplate> findByIdAndExperimentIdAndExperimentUserId(Long id, Long experimentId, Long userId);
}
