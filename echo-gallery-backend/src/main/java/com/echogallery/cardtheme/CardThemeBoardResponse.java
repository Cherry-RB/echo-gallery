package com.echogallery.cardtheme;

import java.time.ZonedDateTime;
import java.util.List;

import com.echogallery.tag.Tag;

public record CardThemeBoardResponse(
        Long id,
        String name,
        CardThemeBoardTagMode tagMode,
        boolean isDefault,
        int displayOrder,
        List<TagReference> tags,
        ZonedDateTime createdAt,
        ZonedDateTime updatedAt) {

    public static CardThemeBoardResponse from(CardThemeBoard board) {
        List<TagReference> tags = board.getTags().stream()
                .sorted(java.util.Comparator.comparing(Tag::getName))
                .map(tag -> new TagReference(tag.getId(), tag.getName()))
                .toList();
        return new CardThemeBoardResponse(
                board.getId(),
                board.getName(),
                board.getTagMode(),
                board.isDefaultTheme(),
                board.getDisplayOrder(),
                tags,
                board.getCreatedAt(),
                board.getUpdatedAt());
    }

    public record TagReference(Long id, String name) {
    }
}
