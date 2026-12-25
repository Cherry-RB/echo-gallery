package com.echogallery.work;

import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface CreativeWorkRepository extends JpaRepository<CreativeWork, Long>, JpaSpecificationExecutor<CreativeWork> {
    @Override @EntityGraph(attributePaths = {"domain", "treasure"})
    org.springframework.data.domain.Page<CreativeWork> findAll(org.springframework.data.jpa.domain.Specification<CreativeWork> spec, org.springframework.data.domain.Pageable pageable);
    Optional<CreativeWork> findByIdAndUserId(Long id, Long userId);
    @EntityGraph(attributePaths = {"domain", "treasure"})
    java.util.List<CreativeWork> findByTreasureIdAndUserIdOrderByEditedAtDescIdDesc(Long treasureId, Long userId);
    java.util.List<CreativeWork> findByDomainIdAndUserId(Long domainId, Long userId);
    java.util.List<CreativeWork> findByUserId(Long owner);
    long countByUserId(Long userId);
    long countByUserIdAndArchivedFalse(Long userId);
    @Modifying @Query("delete from CreativeWork w where w.user.id = :owner")
    void deleteOwner(@Param("owner") Long owner);
}
