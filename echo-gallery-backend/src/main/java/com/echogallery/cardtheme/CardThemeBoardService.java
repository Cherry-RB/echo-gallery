package com.echogallery.cardtheme;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.tag.Tag;
import com.echogallery.tag.TagRepository;
import com.echogallery.user.User;
import com.echogallery.user.UserRepository;
import com.echogallery.util.SecurityUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CardThemeBoardService {

    private final CardThemeBoardRepository boards;
    private final TagRepository tags;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public List<CardThemeBoardResponse> list() {
        return boards.findAllByUserIdOrdered(owner()).stream().map(CardThemeBoardResponse::from).toList();
    }

    @Transactional
    public CardThemeBoardResponse create(CardThemeBoardRequests.Upsert request) {
        Long userId = owner();
        User user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "使用者不存在"));
        CardThemeBoard board = new CardThemeBoard(
                user,
                normalizedName(request.name()),
                request.tagMode(),
                boards.maxDisplayOrderByUserId(userId) + 1,
                resolveTags(userId, request.tagIds()));
        try {
            return CardThemeBoardResponse.from(boards.saveAndFlush(board));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "相同主題名稱已存在");
        }
    }

    @Transactional
    public CardThemeBoardResponse update(Long id, CardThemeBoardRequests.Upsert request) {
        CardThemeBoard board = owned(id, owner());
        board.update(normalizedName(request.name()), request.tagMode(), resolveTags(owner(), request.tagIds()));
        try {
            return CardThemeBoardResponse.from(boards.saveAndFlush(board));
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "相同主題名稱已存在");
        }
    }

    @Transactional
    public List<CardThemeBoardResponse> reorder(CardThemeBoardRequests.Order request) {
        Long userId = owner();
        List<CardThemeBoard> current = boards.findAllByUserIdOrdered(userId);
        List<Long> requested = request.themeBoardIds().stream().distinct().toList();
        Set<Long> currentIds = current.stream().map(CardThemeBoard::getId).collect(java.util.stream.Collectors.toSet());
        if (requested.size() != request.themeBoardIds().size() || requested.size() != current.size() || !currentIds.equals(new java.util.HashSet<>(requested))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "主題排序必須包含全部主題且不可重複");
        }
        var byId = current.stream().collect(java.util.stream.Collectors.toMap(CardThemeBoard::getId, board -> board));
        for (int index = 0; index < requested.size(); index++) {
            byId.get(requested.get(index)).setDisplayOrder(index + 1);
        }
        return boards.findAllByUserIdOrdered(userId).stream().map(CardThemeBoardResponse::from).toList();
    }

    @Transactional
    public CardThemeBoardResponse setDefault(Long id) {
        Long userId = owner();
        CardThemeBoard board = owned(id, userId);
        boards.clearDefaultByUserId(userId);
        board.setDefaultTheme(true);
        return CardThemeBoardResponse.from(boards.saveAndFlush(board));
    }

    @Transactional
    public void clearDefault() {
        boards.clearDefaultByUserId(owner());
    }

    @Transactional
    public void delete(Long id) {
        boards.delete(owned(id, owner()));
    }

    @Transactional(readOnly = true)
    public ThemeScope scope(Long id, Long userId) {
        CardThemeBoard board = owned(id, userId);
        return new ThemeScope(
                board.getId(),
                board.getTags().stream().map(Tag::getId).toList(),
                board.getTagMode());
    }

    @Transactional
    public void removeTagFromOwnedBoards(Tag tag) {
        boards.findAllUsingTag(tag.getUser().getId(), tag.getId()).forEach(board -> board.removeTag(tag.getId()));
    }

    @Transactional
    public void clearOwner(Long userId) {
        List<CardThemeBoard> current = boards.findAllByUserIdOrdered(userId);
        boards.deleteAll(current);
        boards.flush();
    }

    private CardThemeBoard owned(Long id, Long userId) {
        return boards.findByIdAndUserIdWithTags(id, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到主題看板"));
    }

    private Set<Tag> resolveTags(Long userId, List<Long> requestedIds) {
        List<Long> ids = requestedIds.stream().distinct().toList();
        List<Tag> selected = tags.findAllById(ids);
        if (selected.size() != ids.size() || selected.stream().anyMatch(tag -> !tag.getUser().getId().equals(userId))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "標籤不存在或不可用");
        }
        return new LinkedHashSet<>(selected);
    }

    private String normalizedName(String name) {
        String normalized = name.trim();
        if (normalized.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "主題名稱不可空白");
        }
        return normalized;
    }

    private Long owner() {
        Long userId = SecurityUtil.getCurrentUserId();
        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "需要登入");
        }
        return userId;
    }

    public record ThemeScope(Long id, List<Long> tagIds, CardThemeBoardTagMode tagMode) {
    }
}
