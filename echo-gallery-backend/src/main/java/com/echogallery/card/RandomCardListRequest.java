package com.echogallery.card;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record RandomCardListRequest(
        @Min(value = 1, message = "每頁至少顯示 1 張卡片")
        @Max(value = 100, message = "每頁最多顯示 100 張卡片")
        Integer pageSize,
        @NotNull(message = "隨機輪次不可空白") UUID seed,
        String cursor,
        @Positive(message = "主題看板格式錯誤") Long themeBoardId) {
}
