package com.echogallery.cardtheme;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CardThemeBoardRepository extends JpaRepository<CardThemeBoard, Long> {

    @EntityGraph(attributePaths = "tags")
    @Query("select distinct board from CardThemeBoard board where board.user.id = :userId order by board.displayOrder asc, board.id asc")
    List<CardThemeBoard> findAllByUserIdOrdered(@Param("userId") Long userId);

    @EntityGraph(attributePaths = "tags")
    @Query("select distinct board from CardThemeBoard board where board.id = :id and board.user.id = :userId")
    Optional<CardThemeBoard> findByIdAndUserIdWithTags(@Param("id") Long id, @Param("userId") Long userId);

    @Query("select coalesce(max(board.displayOrder), 0) from CardThemeBoard board where board.user.id = :userId")
    int maxDisplayOrderByUserId(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true)
    @Query("update CardThemeBoard board set board.defaultTheme = false where board.user.id = :userId and board.defaultTheme = true")
    int clearDefaultByUserId(@Param("userId") Long userId);

    @EntityGraph(attributePaths = "tags")
    @Query("select distinct board from CardThemeBoard board join board.tags tag where board.user.id = :userId and tag.id = :tagId")
    List<CardThemeBoard> findAllUsingTag(@Param("userId") Long userId, @Param("tagId") Long tagId);
}
