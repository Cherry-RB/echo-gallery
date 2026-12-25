package com.echogallery.thinking;

import java.util.Map;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ThinkingSummaryIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Test void summariesSearchAndSortWithoutLoadingLongBodyEntities() throws Exception {
        String token = register(); long id = issue(token, "長文議題");
        long domain = domain(token);
        send(patch("/api/thinking/issues/{id}/info", id), token,
                Map.of("expectedInfoVersion", 0, "domainId", domain, "description", "😀".repeat(301),
                        "currentFocus", "焦".repeat(401))).andExpect(status().isOk());
        String history = "本文專用搜尋詞" + "長".repeat(300000);
        send(put("/api/thinking/issues/{id}/content/history", id), token,
                Map.of("text", history, "expectedContentVersion", 0)).andExpect(status().isOk());
        send(post("/api/thinking/issues/{id}/records", id), token,
                Map.of("text", "😀".repeat(601), "requestId", java.util.UUID.randomUUID(), "expectedContentVersion", 1))
                .andExpect(status().isOk());
        issue(token, "沒有最新紀錄的議題");
        issue(register(), "他人的長文議題");
        em.flush(); em.clear();
        var statistics = em.unwrap(Session.class).getSessionFactory().getStatistics();
        boolean previous = statistics.isStatisticsEnabled();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        try {
            send(get("/api/thinking/issues").param("keyword", "本文專用搜尋詞").param("sort", "latest").param("size", "1"), token, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                    .andExpect(jsonPath("$.content[0].id").value(id))
                    .andExpect(jsonPath("$.content[0].description").value("😀".repeat(300) + "…"))
                    .andExpect(jsonPath("$.content[0].currentFocus").value("焦".repeat(400) + "…"))
                    .andExpect(jsonPath("$.content[0].latestPreview").value("😀".repeat(600) + "…"))
                    .andExpect(jsonPath("$.content[0].domain.id").value(domain))
                    .andExpect(jsonPath("$.content[0].hasHistory").value(true))
                    .andExpect(jsonPath("$.content[0].historyText").doesNotExist())
                    .andExpect(jsonPath("$.content[0].latestText").isEmpty());
            send(get("/api/thinking/issues").param("sort", "latest"), token, null)
                    .andExpect(jsonPath("$.content[0].id").value(id)).andExpect(jsonPath("$.totalElements").value(2));
            send(get("/api/overview/current"), token, null).andExpect(status().isOk());
            send(get("/api/creative-works/candidates").param("kind", "ISSUE"), token, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
            assertThat(statistics.getEntityStatistics(ThinkingIssue.class.getName()).getLoadCount()).isZero();
            send(get("/api/thinking/issues/{id}/content", id), token, null)
                    .andExpect(jsonPath("$.historyText").value(history));
            assertThat(statistics.getEntityStatistics(ThinkingIssue.class.getName()).getLoadCount()).isPositive();
        } finally {
            statistics.setStatisticsEnabled(previous);
        }
    }
}
