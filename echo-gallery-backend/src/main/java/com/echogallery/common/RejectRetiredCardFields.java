package com.echogallery.common;

import java.util.Set;
import com.fasterxml.jackson.annotation.JsonAnySetter;

public interface RejectRetiredCardFields {
    Set<String> RETIRED_FIELDS = Set.of("cardId", "cardIds", "sourceCardIds", "relatedCardId", "kind",
            "expectedCardIds", "expectedExperimentId", "expectedTreasureIds",
            "experimentId", "recordId", "sourceExperimentId");

    @JsonAnySetter
    default void rejectRetiredField(String name, Object value) {
        if (RETIRED_FIELDS.contains(name)) {
            throw new IllegalArgumentException("舊引用欄位已退場，請重新整理並使用素材連結、議題及目前版本欄位");
        }
    }
}
