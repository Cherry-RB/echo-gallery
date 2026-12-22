package com.echogallery.common;

import java.util.Set;
import com.fasterxml.jackson.annotation.JsonAnySetter;

public interface RejectRetiredCardFields {
    Set<String> RETIRED_FIELDS = Set.of("cardId", "cardIds", "sourceCardIds", "relatedCardId", "kind",
            "expectedCardIds", "expectedExperimentId", "expectedTreasureIds");

    @JsonAnySetter
    default void rejectRetiredField(String name, Object value) {
        if (RETIRED_FIELDS.contains(name)) {
            throw new IllegalArgumentException("收藏卡片引用已退場，請改用素材連結及目前版本欄位");
        }
    }
}
