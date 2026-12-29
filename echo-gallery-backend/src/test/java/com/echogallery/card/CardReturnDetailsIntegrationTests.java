package com.echogallery.card;

import com.echogallery.support.AuthenticatedIntegrationTestBase;
import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CardReturnDetailsIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Autowired Clock clock;

    @Test void overviewDetailsMatchOwnedCountsAcrossStatesDatesAndSnoozeBoundaries() throws Exception {
        String token = register();
        var today = ZonedDateTime.now(clock).toLocalDate().atStartOfDay(clock.getZone());
        card(token, "已到期", 10, today.minusDays(1), null, null, 3, false);
        card(token, "今日已提供", 10, today.plusDays(20), today, today, 6, false);
        card(token, "未來排程", 10, today.plusDays(2), null, today.minusDays(1), 11, false);
        card(token, "暫停仍可查延後次數", null, null, null, today.minusDays(1), 5, false);
        card(token, "缺週期", null, today.plusDays(3), null, null, 0, false);
        card(token, "缺日期", 10, null, null, null, 0, false);
        card(token, "封存不混入未封存明細", 10, today, null, null, 4, true);
        card(register(), "他人資料", 10, today, null, null, 4, false);
        em.flush();

        var overview = read(send(get("/api/overview/card-return"), token, null).andExpect(status().isOk()));
        var state = overview.get("state");
        matches(token, state.get("todayReturnPoolCount"), "todayReturnPool", "true");
        matches(token, state.get("recurringCardCount"), "recurrenceStatus", "ACTIVE");
        matches(token, state.get("pausedCardCount"), "recurrenceStatus", "PAUSED");
        matches(token, state.get("archivedCardCount"), "archiveStatus", "ARCHIVED");
        matches(token, state.get("needsProcessingCardCount"), "needsProcessing", "true");
        matches(token, state.get("neverReviewedCardCount"), "neverReviewed", "true");
        matches(token, state.get("scheduleIssueCardCount"), "scheduleIssue", "true");
        for (JsonNode band : overview.get("cadenceBands")) {
            String key = band.get("key").asText();
            String[] bounds = key.replace("+", "").split("-");
            matches(token, band.get("cardCount"), "recurrenceStatus", "ACTIVE", "minIntervalDays", bounds[0],
                    "maxIntervalDays", bounds.length > 1 ? bounds[1] : "365");
        }
        for (JsonNode day : overview.get("forecastDays")) {
            matches(token, day.get("cardCount"), "forecastDate", day.get("date").asText());
        }
        matches(token, overview.get("snoozeBands").get(0).get("cardCount"), "minSnoozeCount", "3", "maxSnoozeCount", "5");
        matches(token, overview.get("snoozeBands").get(1).get("cardCount"), "minSnoozeCount", "6", "maxSnoozeCount", "10");
        matches(token, overview.get("snoozeBands").get(2).get("cardCount"), "minSnoozeCount", "11");
        send(get("/api/cards/search").param("minSnoozeCount", "3").param("maxSnoozeCount", "5"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test void rejectsInvalidSnoozeRangesAndDates() throws Exception {
        String token = register();
        send(get("/api/cards/search").param("minSnoozeCount", "-1"), token, null).andExpect(status().isBadRequest());
        send(get("/api/cards/search").param("minSnoozeCount", "6").param("maxSnoozeCount", "5"), token, null).andExpect(status().isBadRequest());
        send(get("/api/cards/search").param("forecastDate", "2026-13-01"), token, null).andExpect(status().isBadRequest());
    }

    private void matches(String token, JsonNode count, String... params) throws Exception {
        var request = get("/api/cards/search");
        for (int index = 0; index < params.length; index += 2) request.param(params[index], params[index + 1]);
        send(request, token, null).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(count.asInt()));
    }

    private void card(String token, String title, Integer interval, ZonedDateTime next, ZonedDateTime offered,
            ZonedDateTime opened, int snoozes, boolean archived) throws Exception {
        long id = read(send(post("/api/cards"), token, Map.of("type", "note", "title", title, "intervalDays", 10))
                .andExpect(status().isOk())).get("id").asLong();
        var card = em.find(Card.class, id);
        card.setIntervalDays(interval); card.setNextShowAt(next); card.setLastOfferedAt(offered);
        card.setLastOpenAt(opened); card.setSnoozeCount(snoozes); card.setArchived(archived);
    }
}
