package com.echogallery.cardtheme;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class CardThemeBoardRequests {

    private CardThemeBoardRequests() {
    }

    public record Upsert(
            @NotBlank(message = "主題名稱不可空白") @Size(max = 100, message = "主題名稱不可超過 100 個字元") String name,
            @NotEmpty(message = "請至少選擇一個標籤") @Size(max = 50, message = "一次最多選擇 50 個標籤") List<@NotNull @Positive(message = "標籤 ID 必須大於 0") Long> tagIds,
            @NotNull(message = "請選擇標籤比對規則") CardThemeBoardTagMode tagMode) {
    }

    public record Order(
            @NotEmpty(message = "主題排序不可空白") List<@NotNull @Positive(message = "主題 ID 必須大於 0") Long> themeBoardIds) {
    }
}
