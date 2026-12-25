package com.echogallery.overview;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class OverviewIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Test void overviewUsesOwnedActiveIssuesAndActualAppendReceiptsRatherThanEditableCounter() throws Exception {
        String token = register(); long id = issue(token, "可接續的議題");
        long paused = issue(token, "暫放");
        send(patch("/api/thinking/issues/{id}/info", paused), token, Map.of("status", "PAUSED", "expectedInfoVersion", 0));
        issue(register(), "他人的內容");
        send(put("/api/thinking/issues/{id}/counter", id), token, Map.of("value", 120, "expectedCounterVersion", 0)).andExpect(status().isOk());
        var append = Map.of("text", "一次真正的補充", "requestId", UUID.randomUUID(), "expectedContentVersion", 0);
        send(post("/api/thinking/issues/{id}/records", id), token, append).andExpect(status().isOk());
        send(post("/api/thinking/issues/{id}/records", id), token, append).andExpect(status().isOk());
        send(post("/api/thinking/issues/{id}/materials", id), token,
                Map.of("material", Map.of("url", "https://example.com/source"), "expectedMaterialsVersion", 0)).andExpect(status().isOk());
        send(get("/api/overview/current"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.activeIssueCount").value(1))
                .andExpect(jsonPath("$.thinkingIssues[0].id").value(id))
                .andExpect(jsonPath("$.thinkingIssues[0].recordCount").value(121));
        send(get("/api/overview/recent").param("periodDays", "7"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.period.activities[?(@.key == 'thinking-record')].value").value(org.hamcrest.Matchers.contains(1)))
                .andExpect(jsonPath("$.period.recentThinkingMaterials[0].issueId").value(id));
        send(get("/api/overview/recent").param("periodDays", "8"), token, null).andExpect(status().isBadRequest());
    }
}
