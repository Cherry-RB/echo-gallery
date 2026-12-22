package com.echogallery.treasure;

import java.util.List;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface TreasureMaterialRepository extends JpaRepository<TreasureMaterial, Long> {
    List<TreasureMaterial> findByTreasureIdOrderById(Long id);
    void deleteByTreasureId(Long id);
    @Modifying @Query("delete from TreasureMaterial material where material.treasure.user.id = :owner")
    void deleteOwner(@Param("owner") Long owner);
}
