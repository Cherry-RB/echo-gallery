package com.echogallery.experiment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NourishmentFeelingRepository extends JpaRepository<NourishmentFeeling, Long> {

    @Query("select feeling from NourishmentFeeling feeling "
            + "where feeling.user.id = :userId and (:archived is null or feeling.archived = :archived) "
            + "order by feeling.displayOrder asc, feeling.id asc")
    List<NourishmentFeeling> findAllByOwner(
            @Param("userId") Long userId, @Param("archived") Boolean archived);

    Optional<NourishmentFeeling> findByIdAndUserId(Long id, Long userId);

    @Query("select coalesce(max(feeling.displayOrder), 0) from NourishmentFeeling feeling "
            + "where feeling.user.id = :userId")
    int maxDisplayOrderByUserId(@Param("userId") Long userId);

    List<NourishmentFeeling> findAllByUserIdAndIdIn(Long userId, Collection<Long> ids);
}
