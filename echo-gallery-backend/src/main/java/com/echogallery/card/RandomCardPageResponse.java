package com.echogallery.card;

import java.util.List;

public record RandomCardPageResponse(
        List<CardSummaryResponse> content,
        String nextCursor,
        boolean hasMore,
        String fingerprint,
        long total) {
}
