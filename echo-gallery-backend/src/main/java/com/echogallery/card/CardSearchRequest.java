package com.echogallery.card;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CardSearchRequest {

    @Positive(message = "Card ID 必須大於 0")
    private Long id;

    @Size(max = 255, message = "卡片標題不可超過 255 個字元")
    private String title;

    @Valid
    @Size(max = 50, message = "一次最多查詢 50 個標籤")
    private List<@Positive(message = "標籤 ID 必須大於 0") Long> tagIds = new ArrayList<>();

    private CardSearchTagMode tagMode = CardSearchTagMode.OR;

    private Boolean needsProcessing;

    private CardSearchArchiveStatus archiveStatus = CardSearchArchiveStatus.ACTIVE;

    private CardSearchRecurrenceStatus recurrenceStatus = CardSearchRecurrenceStatus.ALL;

    @Min(value = 1, message = "最短回流週期不可小於 1 天")
    @Max(value = 365, message = "最短回流週期不可超過 365 天")
    private Integer minIntervalDays;

    @Min(value = 1, message = "最長回流週期不可小於 1 天")
    @Max(value = 365, message = "最長回流週期不可超過 365 天")
    private Integer maxIntervalDays;

    @Min(value = 0, message = "延後次數不可小於 0")
    private Integer minSnoozeCount;

    @Min(value = 0, message = "延後次數不可小於 0")
    private Integer maxSnoozeCount;

    private boolean neverReviewed;
    private boolean scheduleIssue;
    private boolean todayReturnPool;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate forecastDate;

    private CardSearchSortBy sortBy = CardSearchSortBy.UPDATED_AT;

    private CardSearchDirection direction = CardSearchDirection.DESC;

    @Min(value = 0, message = "頁碼不可小於 0")
    private int page = 0;

    @Min(value = 1, message = "每頁筆數至少為 1")
    @Max(value = 100, message = "每頁筆數不可超過 100")
    private int size = 20;

    @AssertTrue(message = "最短回流週期不可大於最長回流週期")
    public boolean isIntervalRangeValid() {
        return minIntervalDays == null
                || maxIntervalDays == null
                || minIntervalDays <= maxIntervalDays;
    }

    @AssertTrue(message = "最少延後次數不可大於最多延後次數")
    public boolean isSnoozeRangeValid() {
        return minSnoozeCount == null || maxSnoozeCount == null || minSnoozeCount <= maxSnoozeCount;
    }

    @AssertTrue(message = "已暫停回流不可搭配回流週期範圍")
    public boolean isPausedRecurrenceFilterValid() {
        return recurrenceStatus != CardSearchRecurrenceStatus.PAUSED
                || (minIntervalDays == null && maxIntervalDays == null);
    }
}
