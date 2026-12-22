package com.echogallery.experiment;

import java.util.List;
import java.time.ZonedDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperimentRecordReferenceRepository extends JpaRepository<ExperimentRecordReference, Long> {
    List<ExperimentRecordReference> findByRecordIdOrderByIdAsc(Long recordId);
    void deleteByRecordId(Long recordId);

    @Query("select ref from ExperimentRecordReference ref join fetch ref.record record join fetch record.experiment experiment " +
            "where experiment.user.id = :userId and ref.createdAt >= :startAt and ref.createdAt < :endAt order by ref.createdAt desc, ref.id desc")
    List<ExperimentRecordReference> findRecentReferences(@Param("userId") Long userId,
            @Param("startAt") ZonedDateTime startAt, @Param("endAt") ZonedDateTime endAt);
}
