package com.echogallery.card;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.echogallery.tag.Tag;
import com.echogallery.tag.TagRepository;
import com.echogallery.cardtheme.CardThemeBoardService;
import com.echogallery.cardtheme.CardThemeBoardTagMode;
import com.echogallery.user.User;
import com.echogallery.user.UserRepository;
import com.echogallery.util.SecurityUtil;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor // 自動注入 Repository
public class CardService {
    private final com.echogallery.goal.GoalActivityRecorder goalActivity;

    private final CardRepository cardRepository;
    private final UserRepository userRepository;
    private final TagRepository tagRepository;
    private final CardThemeBoardService cardThemeBoardService;
    private final Clock clock;
    private final com.echogallery.treasure.TreasureLifecycle treasureLifecycle;

    // 給查詢用:排他上界(今天結束 = 明天開始)
    public ZonedDateTime getStartOfTomorrowTaipei() {
        return ZonedDateTime.now(clock).toLocalDate().plusDays(1).atStartOfDay(clock.getZone());
    }

    // 給建卡/回流用:今天的起算基準
    private ZonedDateTime getStartOfTodayTaipei() {
        return ZonedDateTime.now(clock).toLocalDate().atStartOfDay(clock.getZone());
    }

    @Transactional(readOnly = true)
    public List<CardSummaryResponse> getCardList(CardListRequest request){

        // 1. 安全地從安全上下文取得目前登入的 userId，落實多租戶資料隔離
        Long userId = SecurityUtil.getCurrentUserId();

        // 2. 防禦性程式設計：處理分頁參數預設值
        // 前端通常習慣從第 1 頁開始算（pageNumber），但 Spring Data JPA 的 PageRequest 是從第 0 頁開始
        int page = (request.getPageNumber() != null && request.getPageNumber() > 0) ? request.getPageNumber() - 1 : 0;
        int requestedSize = (request.getPageSize() != null && request.getPageSize() > 0) ? request.getPageSize() : 10;
        int size = Math.min(requestedSize, 100);

        // 3. 建立分頁與排序條件（依據更新時間降冪排序）
        Pageable pageable = PageRequest.of(page, size,
            Sort.by(Sort.Direction.DESC, "updatedAt")
            .and(Sort.by(Sort.Direction.DESC, "id"))
        );

        // 4. 根據看板類型，查出該使用者的分頁卡片資料
        BoardType boardType = BoardType.from(request.getBoardType());
        if (request.getThemeBoardId() != null) {
            if (boardType == BoardType.TODAY || boardType == BoardType.RANDOM) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "此檢視方式請使用對應的卡片查詢入口");
            }
            var scope = cardThemeBoardService.scope(request.getThemeBoardId(), userId);
            if (scope.tagIds().isEmpty()) {
                return List.of();
            }
            boolean archived = boardType == BoardType.ARCHIVED;
            Integer snoozeThreshold = boardType == BoardType.SNOOZED
                    ? request.getThreshold() <= 0 ? 10 : request.getThreshold()
                    : null;
            Specification<Card> themedSpecification = CardSearchSpecifications.withTags(
                    userId,
                    scope.tagIds(),
                    scope.tagMode() == CardThemeBoardTagMode.AND ? CardSearchTagMode.AND : CardSearchTagMode.OR,
                    archived,
                    snoozeThreshold);
            Pageable themedPageable = boardType == BoardType.HOT
                    ? PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "likeCount")
                            .and(Sort.by(Sort.Direction.DESC, "updatedAt"))
                            .and(Sort.by(Sort.Direction.DESC, "id")))
                    : pageable;
            Page<Card> themedCards = cardRepository.findAll(
                    themedSpecification,
                    themedPageable);
            return toSummaryResponses(userId, themedCards.getContent());
        }

        Page<Card> cardPage = switch (boardType) {
            // Sort.by(Sort.Direction.DESC, "nextShowAt").and(Sort.by(Sort.Direction.DESC, "id"))
            case TODAY -> {
                Pageable todayPageable = PageRequest.of(page, size,
                    Sort.by(Sort.Direction.DESC, "nextShowAt")
                    .and(Sort.by(Sort.Direction.DESC, "createdAt"))
                    .and(Sort.by(Sort.Direction.DESC, "id"))
                );
                yield cardRepository.findTodayCards(userId, getStartOfTomorrowTaipei(), todayPageable);
            }
            case ALL -> cardRepository.findByUserIdAndIsArchivedFalse(userId, pageable);
            case HOT -> cardRepository.findHotCards(userId, pageable);
            case RANDOM -> throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "隨機看板請使用 cursor 查詢");
            case ARCHIVED -> cardRepository.findByUserIdAndIsArchivedTrue(userId, pageable);
            case SNOOZED -> cardRepository.findSnoozedCards(userId, request.getThreshold() <= 0 ? 10 : request.getThreshold(), pageable);
        };

        // 5. 轉換為 Response DTO 列表回傳
        return toSummaryResponses(userId, cardPage.getContent());
    }

    @Transactional(readOnly = true)
    public RandomCardPageResponse getRandomCards(RandomCardListRequest request) {
        Long userId = SecurityUtil.getCurrentUserId();
        int size = request.pageSize() == null ? 15 : Math.max(1, Math.min(request.pageSize(), 100));
        Long startId = request.startId();
        Long cursorId = request.cursorId();

        if ((startId == null) != (cursorId == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "隨機起點與游標必須同時提供");
        }

        if (request.themeBoardId() != null) {
            var scope = cardThemeBoardService.scope(request.themeBoardId(), userId);
            if (scope.tagIds().isEmpty()) {
                return new RandomCardPageResponse(List.of(), null, null, false);
            }
            Specification<Card> themedSpecification = CardSearchSpecifications.withTags(
                    userId,
                    scope.tagIds(),
                    scope.tagMode() == CardThemeBoardTagMode.AND ? CardSearchTagMode.AND : CardSearchTagMode.OR,
                    false,
                    null);
            return getRandomCards(themedSpecification, userId, size, startId, cursorId);
        }

        Pageable limit = PageRequest.of(0, size);
        if (startId == null) {
            long totalCards = cardRepository.countByUserIdAndIsArchivedFalse(userId);
            if (totalCards == 0) {
                return new RandomCardPageResponse(List.of(), null, null, false);
            }

            long randomOffset = ThreadLocalRandom.current().nextLong(totalCards);
            Long selectedStartId = cardRepository.findActiveCardIds(
                            userId, PageRequest.of(Math.toIntExact(randomOffset), 1))
                    .getFirst();
            List<Card> cards = cardRepository
                    .findByUserIdAndIsArchivedFalseAndIdLessThanEqualOrderByIdDesc(
                            userId, selectedStartId, limit);
            Long nextCursorId = cards.getLast().getId();
            boolean hasMore = cardRepository.existsByUserIdAndIsArchivedFalseAndIdLessThan(
                    userId, nextCursorId)
                    || cardRepository.existsByUserIdAndIsArchivedFalseAndIdGreaterThan(userId, selectedStartId);
            return toRandomCardPage(cards, selectedStartId, nextCursorId, hasMore);
        }

        if (cursorId <= startId) {
            List<Card> tailCards = cardRepository
                    .findByUserIdAndIsArchivedFalseAndIdLessThanOrderByIdDesc(userId, cursorId, limit);
            if (!tailCards.isEmpty()) {
                Long nextCursorId = tailCards.getLast().getId();
                boolean hasMore = cardRepository.existsByUserIdAndIsArchivedFalseAndIdLessThan(
                        userId, nextCursorId)
                        || cardRepository.existsByUserIdAndIsArchivedFalseAndIdGreaterThan(userId, startId);
                return toRandomCardPage(tailCards, startId, nextCursorId, hasMore);
            }

            List<Card> wrappedCards = cardRepository
                    .findByUserIdAndIsArchivedFalseAndIdGreaterThanOrderByIdDesc(userId, startId, limit);
            if (wrappedCards.isEmpty()) {
                return new RandomCardPageResponse(List.of(), startId, cursorId, false);
            }
            Long nextCursorId = wrappedCards.getLast().getId();
            boolean hasMore = cardRepository
                    .existsByUserIdAndIsArchivedFalseAndIdLessThanAndIdGreaterThan(
                            userId, nextCursorId, startId);
            return toRandomCardPage(wrappedCards, startId, nextCursorId, hasMore);
        }

        List<Card> wrappedCards = cardRepository
                .findByUserIdAndIsArchivedFalseAndIdLessThanAndIdGreaterThanOrderByIdDesc(
                        userId, cursorId, startId, limit);
        if (wrappedCards.isEmpty()) {
            return new RandomCardPageResponse(List.of(), startId, cursorId, false);
        }
        Long nextCursorId = wrappedCards.getLast().getId();
        boolean hasMore = cardRepository.existsByUserIdAndIsArchivedFalseAndIdLessThanAndIdGreaterThan(
                userId, nextCursorId, startId);
        return toRandomCardPage(wrappedCards, startId, nextCursorId, hasMore);
    }

    private RandomCardPageResponse getRandomCards(
            Specification<Card> scope,
            Long userId,
            int size,
            Long startId,
            Long cursorId) {
        Pageable limit = PageRequest.of(0, size, Sort.by(Sort.Direction.DESC, "id"));
        if (startId == null) {
            long totalCards = cardRepository.count(scope);
            if (totalCards == 0) {
                return new RandomCardPageResponse(List.of(), null, null, false);
            }
            long randomOffset = ThreadLocalRandom.current().nextLong(totalCards);
            Long selectedStartId = cardRepository.findAll(
                    scope,
                    PageRequest.of(Math.toIntExact(randomOffset), 1, Sort.by(Sort.Direction.DESC, "id")))
                    .getContent()
                    .getFirst()
                    .getId();
            List<Card> cards = cardRepository.findAll(
                    scope.and(idLessThanOrEqualTo(selectedStartId)), limit).getContent();
            Long nextCursorId = cards.getLast().getId();
            boolean hasMore = cardRepository.exists(scope.and(idLessThan(nextCursorId)))
                    || cardRepository.exists(scope.and(idGreaterThan(selectedStartId)));
            return toRandomCardPage(userId, cards, selectedStartId, nextCursorId, hasMore);
        }

        if (cursorId <= startId) {
            List<Card> tailCards = cardRepository.findAll(scope.and(idLessThan(cursorId)), limit).getContent();
            if (!tailCards.isEmpty()) {
                Long nextCursorId = tailCards.getLast().getId();
                boolean hasMore = cardRepository.exists(scope.and(idLessThan(nextCursorId)))
                        || cardRepository.exists(scope.and(idGreaterThan(startId)));
                return toRandomCardPage(userId, tailCards, startId, nextCursorId, hasMore);
            }
            List<Card> wrappedCards = cardRepository.findAll(scope.and(idGreaterThan(startId)), limit).getContent();
            if (wrappedCards.isEmpty()) {
                return new RandomCardPageResponse(List.of(), startId, cursorId, false);
            }
            Long nextCursorId = wrappedCards.getLast().getId();
            boolean hasMore = cardRepository.exists(scope.and(idLessThanAndGreaterThan(nextCursorId, startId)));
            return toRandomCardPage(userId, wrappedCards, startId, nextCursorId, hasMore);
        }

        List<Card> wrappedCards = cardRepository.findAll(
                scope.and(idLessThanAndGreaterThan(cursorId, startId)), limit).getContent();
        if (wrappedCards.isEmpty()) {
            return new RandomCardPageResponse(List.of(), startId, cursorId, false);
        }
        Long nextCursorId = wrappedCards.getLast().getId();
        boolean hasMore = cardRepository.exists(scope.and(idLessThanAndGreaterThan(nextCursorId, startId)));
        return toRandomCardPage(userId, wrappedCards, startId, nextCursorId, hasMore);
    }

    private Specification<Card> idLessThanOrEqualTo(Long id) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.lessThanOrEqualTo(root.get("id"), id);
    }

    private Specification<Card> idLessThan(Long id) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.lessThan(root.get("id"), id);
    }

    private Specification<Card> idGreaterThan(Long id) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.greaterThan(root.get("id"), id);
    }

    private Specification<Card> idLessThanAndGreaterThan(Long upperExclusive, Long lowerExclusive) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.and(
                criteriaBuilder.lessThan(root.get("id"), upperExclusive),
                criteriaBuilder.greaterThan(root.get("id"), lowerExclusive));
    }

    private RandomCardPageResponse toRandomCardPage(
            List<Card> cards,
            Long startId,
            Long cursorId,
            boolean hasMore) {
        return new RandomCardPageResponse(
                cards.stream().map(this::convertToSummaryResponse).toList(),
                startId,
                cursorId,
                hasMore);
    }

    private RandomCardPageResponse toRandomCardPage(
            Long userId,
            List<Card> cards,
            Long startId,
            Long cursorId,
            boolean hasMore) {
        return new RandomCardPageResponse(
                toSummaryResponses(userId, cards),
                startId,
                cursorId,
                hasMore);
    }

    @Transactional(readOnly = true)
    public PageResponse<CardSummaryResponse> searchCards(CardSearchRequest request) {
        Long userId = SecurityUtil.getCurrentUserId();
        Page<Card> page = cardRepository.findAll(
                CardSearchSpecifications.from(userId, request),
                PageRequest.of(request.getPage(), request.getSize()));

        List<Long> cardIds = page.getContent().stream().map(Card::getId).toList();
        Map<Long, Card> cardsWithTags = cardIds.isEmpty()
                ? Map.of()
                : cardRepository.findAllWithTagsByUserIdAndIdIn(userId, cardIds).stream()
                        .collect(java.util.stream.Collectors.toMap(
                                Card::getId,
                                card -> card,
                                (first, ignored) -> first,
                                LinkedHashMap::new));

        List<CardSummaryResponse> content = cardIds.stream()
                .map(cardsWithTags::get)
                .filter(java.util.Objects::nonNull)
                .map(this::convertToSummaryResponse)
                .toList();
        return new PageResponse<>(content, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    private List<CardSummaryResponse> toSummaryResponses(Long userId, List<Card> cards) {
        List<Long> cardIds = cards.stream().map(Card::getId).toList();
        if (cardIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Card> cardsWithTags = cardRepository.findAllWithTagsByUserIdAndIdIn(userId, cardIds).stream()
                .collect(java.util.stream.Collectors.toMap(
                        Card::getId,
                        card -> card,
                        (first, ignored) -> first,
                        LinkedHashMap::new));
        return cardIds.stream()
                .map(cardsWithTags::get)
                .filter(java.util.Objects::nonNull)
                .map(this::convertToSummaryResponse)
                .toList();
    }

    @Transactional
    public CardDetailResponse getCardDetailById(Long id){
        // 1. 從安全上下文抓取目前發出請求的用戶 ID（對應你前端攔截器帶入的 Token 身份）
        Long currentUserId = SecurityUtil.getCurrentUserId();

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            // 故意拋出 403 Forbidden！這會直接觸發你前端 Axios 攔截器的 case 403 -> "權限不足，拒絕存取"
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權檢視此卡片");
        }

        // 4. 通過檢查，封裝回傳
        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse updateCard(Long cardId, UpdateCardRequest request) {

        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long currentUserId = SecurityUtil.getCurrentUserId();
        treasureLifecycle.lockOwner(currentUserId);

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findByIdForUpdate(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            // 故意拋出 403 Forbidden！這會直接觸發你前端 Axios 攔截器的 case 403 -> "權限不足，拒絕存取"
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權修改此卡片");
        }

        // 4. 處理標籤安全性：走「查無此標籤才建立」的邏輯
        Set<Tag> associatedTags = associateTags(card.getUser(), request.getTags());

        // 5. 將 DTO 轉換為 Entity，並綁定目前登入的使用者
        card.setType(request.getType());
        card.setTitle(request.getTitle());
        card.setUrl(request.getUrl());
        card.setCoverImageUrl(request.getCoverImageUrl());
        boolean contentChanged = !java.util.Objects.equals(card.getCardNote(), request.getCardNote())
                || !java.util.Objects.equals(card.getContent(), request.getContent());
        card.setCardNote(request.getCardNote());
        if (request.getExpectedContentVersion() == null || card.getContentVersion() != request.getExpectedContentVersion()) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.CONFLICT, "卡片正文已有更新，請保留草稿並重新載入");
        }
        if (!java.util.Objects.equals(card.getContent(), request.getContent())) card.setContentVersion(card.getContentVersion() + 1);
        card.setContent(request.getContent());
        if (request.getNeedsProcessing() != null) {
            card.setNeedsProcessing(request.getNeedsProcessing());
        }
        // 透過 clear() 與 addAll() 保持 PersistentSet 的引用，讓 Hibernate 聰明地只做差集 SQL 更新
        card.updateTags(associatedTags);
        // 只有當前端有傳入新的 intervalDays 且跟原本不同時，才重新計算時間
        if (request.getIntervalDays() != null && !java.util.Objects.equals(request.getIntervalDays(), card.getIntervalDays())) {
            card.setIntervalDays(request.getIntervalDays());
            card.setNextShowAt(getStartOfTodayTaipei().plusDays(request.getIntervalDays()));
        }
        card.setArchived(request.getIsArchived());
        if (contentChanged) goalActivity.contentChanged(card);

        // 6. 存入資料庫
        // Card savedCard = cardRepository.save(card);

        // 7. 將結果包裝成 Response DTO 回傳
        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse updateProcessingStatus(Long cardId, CardProcessingStatusRequest request) {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "找不到卡片"));
        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "沒有權限調整這張卡片");
        }
        card.setNeedsProcessing(request.getNeedsProcessing());
        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse createCard(CreateCardRequest request) {
        return convertToDetailResponse(createCardEntity(request));
    }

    /**
     * 供實驗場「長出新卡」共用，確保不同入口遵守同一套建立卡片規則。
     */
    @Transactional
    public Card createCardEntity(CardContentRequest request) {

        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long userId = SecurityUtil.getCurrentUserId();
        treasureLifecycle.lockOwner(userId);

        // 2. 驗證使用者是否存在
        // getReferenceById 取代 findById：延遲載入的代理物件（Proxy），這個代理物件只帶有 ID。當你把它設定給 Card 並儲存時，JPA 只會去抓這個 Proxy 的 ID 寫入 cards.user_id 欄位，全程不會發送查詢 User 的 SQL，直接省掉一次資料庫 I/O
        User user = userRepository.getReferenceById(userId);

        // 3. 處理標籤安全性：走「查無此標籤才建立」的邏輯
        Set<Tag> associatedTags = associateTags(user, request.getTags());

        // 4. 將 DTO 轉換為 Entity，並綁定目前登入的使用者
        Card card = Card.builder()
                .user(user)
                .type(request.getType())
                .title(request.getTitle())
                .coverImageUrl(request.getCoverImageUrl())
                .url(request.getUrl())
                // .sourceType(request.getSourceType())
                .cardNote(request.getCardNote())
                .content(request.getContent())
                .tags(associatedTags) // 關聯安全的標籤庫
                .intervalDays(request.getIntervalDays())
                .nextShowAt(request.getIntervalDays() == null
                        ? null
                        : getStartOfTodayTaipei().plusDays(request.getIntervalDays()))
                .isArchived(false)
                .needsProcessing(Boolean.TRUE.equals(request.getNeedsProcessing()))
                .build();

        // 3. 存入資料庫
        Card savedCard = cardRepository.save(card);
        goalActivity.record("CARD_CREATED", "card-created:" + savedCard.getId(),
                com.echogallery.goal.GoalData.Kind.CARD, savedCard.getId(), java.util.Map.of());

        // 4. 將結果包裝成 Response DTO 回傳
        return savedCard;
    }

    @Transactional
    public CardDetailResponse deleteCardById(Long cardId){

        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long currentUserId = SecurityUtil.getCurrentUserId();

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            // 故意拋出 403 Forbidden！這會直接觸發你前端 Axios 攔截器的 case 403 -> "權限不足，拒絕存取"
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權刪除此卡片");
        }

        treasureLifecycle.detachCard(currentUserId, cardId);

        // 先將要回傳的資料轉為 DTO（因為刪除後該物件就不應再被操作）
        CardDetailResponse response = convertToDetailResponse(card);

        // 4. 執行刪除
        cardRepository.delete(card); // 既然上面已經拿到 card 實體，直接 delete(card) 效能更好

        // 5. 正確回傳 DTO
        return response;
    }

    private Set<Tag> associateTags(User user, List<String> requestTags){

        if(requestTags==null){
            return new java.util.HashSet<>(); // ✨ 永遠回傳空集合，絕對不回傳 null
        }

        // Request validation 已拒絕重複標籤，此處只正規化準備入庫的名稱
        List<String> normalizedTags = requestTags.stream()
            .filter(java.util.Objects::nonNull)
            .map(String::trim)
            .filter(tag -> !tag.isEmpty()) // 防止空白標籤入庫
            .toList();

        // 3. 處理標籤安全性：走「查無此標籤才建立」的邏輯
        Set<Tag> associatedTags = new HashSet<>();

        for (String tagname : normalizedTags){
            // 嚴格隔離：只找「當前登入使用者」的標籤庫
            Tag tag = tagRepository.findByUserIdAndName(user.getId(), tagname)
                        .orElseGet(()->{
                            // 找不到就為該使用者新創一個
                            Tag newTag = Tag.builder().user(user).name(tagname).build();
                            return tagRepository.save(newTag);
                        });
            associatedTags.add(tag);
        }

        return associatedTags;
    }

    public CardSummaryResponse convertToSummaryResponse(Card card){
        CardSummaryResponse response = new CardSummaryResponse();
        response.setId(card.getId());
        response.setType(card.getType());
        response.setTitle(card.getTitle());
        response.setCardNote(card.getCardNote());
        response.setTags(convertTags(card.getTags()));
        response.setLikeAvailableAt(card.getLikeAvailableAt());
        response.setLikeCount(card.getLikeCount());
        response.setUrl(card.getUrl());
        response.setNextShowAt(card.getNextShowAt());
        response.setSnoozeCount(card.getSnoozeCount());
        response.setCreatedAt(card.getCreatedAt());
        response.setIsArchived(card.isArchived());
        response.setIntervalDays(card.getIntervalDays());
        response.setNeedsProcessing(card.isNeedsProcessing());
        return response;
    }

    public CardDetailResponse convertToDetailResponse(Card card) {
        CardDetailResponse response = new CardDetailResponse();
        response.setId(card.getId());
        response.setType(card.getType());
        response.setTitle(card.getTitle());
        response.setTags(convertTags(card.getTags()));
        response.setCoverImageUrl(card.getCoverImageUrl());
        response.setCardNote(card.getCardNote());
        response.setContent(card.getContent());
        response.setContentVersion(card.getContentVersion());
        response.setContentUpdatedAt(card.getContentUpdatedAt());
        response.setUrl(card.getUrl());
        response.setIntervalDays(card.getIntervalDays());
        response.setNextShowAt(card.getNextShowAt());
        response.setOpenCount(card.getOpenCount());
        response.setSnoozeCount(card.getSnoozeCount());
        response.setLikeAvailableAt(card.getLikeAvailableAt());
        response.setLastLikedAt(card.getLastLikedAt());
        response.setLikeCount(card.getLikeCount());
        response.setIsArchived(card.isArchived());
        response.setLastOpenAt(card.getLastOpenAt());
        response.setLastOfferedAt(card.getLastOfferedAt());
        response.setLastInteractionAt(card.getLastInteractionAt());
        response.setNeedsProcessing(card.isNeedsProcessing());
        response.setCreatedAt(card.getCreatedAt());
        response.setUpdatedAt(card.getUpdatedAt());
        response.setSourceType(card.getSourceType());
        return response;
    }

    private List<String> convertTags(Set<Tag> tags){
        // 💡 補上這個邏輯：將 Set<Tag> 轉為 List<String> 填入 DTO
        if (tags != null) {
            List<String> tagNames = tags.stream()
                    .map(Tag::getName)
                    .sorted()
                    .toList();
            return tagNames; // 確保你的 CardResponse 內有 private List<String> tags; 欄位
        }
        return null;
    }

    // ==================== 1. 星號 / 取消星號功能 ====================
    @Transactional
    public CardDetailResponse toggleCardStar(Long cardId, CardStatusRequest request) {
        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long currentUserId = SecurityUtil.getCurrentUserId();

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權操作此卡片的星星狀態");
        }

        ZonedDateTime now = ZonedDateTime.now(clock);

        // 4. 根據 request.getStarStatus() 判斷是「點亮星星(true)」還是「熄滅星星(false)」
        if (Boolean.TRUE.equals(request.getStarStatus())) {

            // 🔒 樂觀更新防禦防線：檢查當前時間是否已經過了冷卻截止時間
            if (card.getLikeAvailableAt() != null && now.isBefore(card.getLikeAvailableAt())) {
                // 如果冷卻時間還沒到，直接拋出 400 Bad Request，防止前端繞過介面直接敲 API
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "星星冷卻中，目前無法點亮");
            }

            card.setLikeCount(card.getLikeCount() + 1);
            card.setLastLikedAt(now);
            card.setLikeAvailableAt(now.plusDays(7)); // ✨ 核心：設定 7 天後才能再次點亮

        } else {
            // 熄滅星星（取消點讚）邏輯
            // 防禦性設計：確保星星數最低為 0，不會扣到變成負數
            card.setLikeCount(Math.max(0, card.getLikeCount() - 1));

            // 取消點讚後，清除冷卻時間，讓使用者可以隨時重新點亮
            card.setLikeAvailableAt(null);
        }

        // 5. 紀錄最後互動時間 (方便後端做排序或統計)
        card.setLastInteractionAt(now);

        // 6. 儲存回資料庫 (在 @Transactional 內，其實不寫 save 也會自動 flush，但寫出來語意更清晰)
        cardRepository.save(card);

        // 7. 直接將更新後的實體轉成你現有的 CardDetailResponse 回傳
        return convertToDetailResponse(card);
    }

    // ==================== 2. 封存 / 取消封存功能 ====================
    @Transactional
    public CardDetailResponse toggleCardArchive(Long cardId, CardStatusRequest request) {
        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long currentUserId = SecurityUtil.getCurrentUserId();

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findById(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權操作此卡片的封存狀態");
        }

        // 4. 更新封存狀態
        if (Boolean.TRUE.equals(request.getArchivedStatus())) {
            card.setArchived(Boolean.TRUE);
        } else {
            card.setArchived(Boolean.FALSE);
        }

        return convertToDetailResponse(card);
    }

    // ==================== 3. 暫停 / 恢復回流 ====================
    @Transactional
    public CardDetailResponse pauseCard(Long cardId) {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        Card card = cardRepository.findByIdForUpdate(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權暫停此卡片的回流");
        }

        card.setIntervalDays(null);
        card.setNextShowAt(null);
        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse resumeCard(Long cardId, ResumeCardRequest request) {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        Card card = cardRepository.findByIdForUpdate(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權恢復此卡片的回流");
        }

        if (java.util.Objects.equals(card.getIntervalDays(), request.getIntervalDays())
                && card.getNextShowAt() != null) {
            return convertToDetailResponse(card);
        }

        card.setIntervalDays(request.getIntervalDays());
        card.setNextShowAt(getStartOfTodayTaipei().plusDays(request.getIntervalDays()));
        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse updateRecurrence(Long cardId, UpdateRecurrenceRequest request) {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        Card card = cardRepository.findByIdForUpdate(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權調整此卡片的回流週期");
        }
        if (card.isArchived()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "封存中的卡片不可調整回流週期");
        }

        card.setIntervalDays(request.getIntervalDays());
        card.setNextShowAt(getStartOfTodayTaipei().plusDays(request.getIntervalDays()));
        if (request.isDeferCurrentOccurrence()) {
            card.setSnoozeCount(card.getSnoozeCount() + 1);
        }
        return convertToDetailResponse(card);
    }

    // ==================== 4. 稍後再看（延遲回流）功能 ====================
    @Transactional
    public CardDetailResponse snoozeCard(Long cardId, CardStatusRequest request) {
        // 1. 安全地從安全上下文取得目前登入的 userId（防範前端越權傳參）
        Long currentUserId = SecurityUtil.getCurrentUserId();

        // 2. 查詢資料庫是否有這張卡片
        Card card = cardRepository.findByIdForUpdate(cardId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        // 3. 核心安全檢查：這張卡片的主人，是目前登入的這名用戶嗎？
        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權延遲此卡片");
        }

        if (card.getIntervalDays() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "卡片回流已暫停，請先恢復回流");
        }

        // 4. 更新下次回流日期：未指定正數時沿用 Card 本身的回流間隔。
        int daysToPlus = request.getNextIntervalDays();
        if(daysToPlus <= 0){
            daysToPlus = (card.getIntervalDays() != null) ? card.getIntervalDays() : 10;
        }

        // 5. 更新下次回流時間，不碰 lastInteractionAt
        card.setNextShowAt(getStartOfTodayTaipei().plusDays(daysToPlus));
        card.setSnoozeCount(card.getSnoozeCount() + 1);

        return convertToDetailResponse(card);
    }

    @Transactional
    public CardDetailResponse readCard(Long cardId) {
        Long currentUserId = SecurityUtil.getCurrentUserId();
        treasureLifecycle.lockOwner(currentUserId);
        Card card = cardRepository.findByIdForUpdate(cardId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "卡片不存在"));

        if (!card.getUser().getId().equals(currentUserId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "您無權操作此卡片");
        }

        // 更新統計與互動時間相關欄位
        if (card.getLastOfferedAt() != null && card.getLastOpenAt() != null
                && !card.getLastOpenAt().toInstant().isBefore(card.getLastOfferedAt().toInstant())) {
            return convertToDetailResponse(card);
        }

        ZonedDateTime now = ZonedDateTime.now(clock);
        if (card.getLastOfferedAt() != null && now.toInstant().isBefore(card.getLastOfferedAt().toInstant())) {
            now = card.getLastOfferedAt();
        }
        card.setOpenCount(card.getOpenCount() + 1);
        goalActivity.record("TODAY_REVIEWED", "review:" + cardId + ":" + card.getOpenCount(),
                com.echogallery.goal.GoalData.Kind.CARD, cardId, java.util.Map.of());
        card.setLastOpenAt(now);
        card.setLastInteractionAt(now);

        // 暫停中的 Card 不會因直接呼叫 read API 而偷偷恢復排程。
        if (card.getIntervalDays() != null) {
            card.setNextShowAt(getStartOfTodayTaipei().plusDays(card.getIntervalDays()));
        } else {
            card.setNextShowAt(null);
        }

        // 如果這張卡之前一直被稍後再看，現在終於被打開詳情，可重置 snoozeCount。
        card.setSnoozeCount(0);

        return convertToDetailResponse(card);
    }

    @Transactional(readOnly = true)
    public List<CardSummaryResponse> getCardListByTag(List<Long> tagIds, String operator){

        // 安全地從安全上下文取得目前登入的 userId，落實多租戶資料隔離
        Long userId = SecurityUtil.getCurrentUserId();

        if (tagIds.isEmpty()) {
            return List.of();
        }

        List<Card> cards;
        if ("AND".equalsIgnoreCase(operator)) {
            cards = cardRepository.findCardsByAllTags(userId, tagIds, (long) tagIds.size());
        } else {
            cards = cardRepository.findCardsByAnyTags(userId, tagIds);
        }
        return cards.stream()
            .map(this::convertToSummaryResponse)
            .toList();
    }

}
