package com.echogallery.thinking;

import java.util.Map;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ThinkingIntegrationTests extends AuthenticatedIntegrationTestBase {
    private static final String ROOT = "/api/thinking/issues";

    @Test void createIsIdempotentAndSupportsUnclassifiedIssuesAndAllStatuses() throws Exception {
        String token = register();
        var payload = Map.of("title", "2027 年想怎麼生活？", "requestId", UUID.randomUUID());
        long id = read(send(post(ROOT), token, payload).andExpect(status().isOk())).get("id").asLong();
        send(post(ROOT), token, payload).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        send(post(ROOT), token, Map.of("title", "修改過的請求", "requestId", payload.get("requestId"))).andExpect(status().isConflict());
        send(get(ROOT).param("unclassified", "true"), token, null).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].domain").isEmpty()).andExpect(jsonPath("$.content[0].latestText").isEmpty());
        int version = 0;
        for (var state : ThinkingStatus.values()) {
            send(patch(ROOT + "/{id}/info", id), token, Map.of("status", state.name(), "expectedInfoVersion", version++))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value(state.name()));
        }
        send(post(ROOT + "/{id}/records", id), token, append("所有狀態都可以補充", 0)).andExpect(status().isOk());
    }

    @Test void appendMovesEditedLatestExactlyOnceAndKeepsIndependentCounterAndVersions() throws Exception {
        String token = register(); long id = issue(token, "嘗試走跑");
        var first = append("第一筆  \n😀", 0);
        send(post(ROOT + "/{id}/records", id), token, first).andExpect(jsonPath("$.issue.recordCount").value(1));
        send(put(ROOT + "/{id}/content/latest", id), token, Map.of("text", "修訂後的第一筆", "expectedContentVersion", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.latestEditedAt").isNotEmpty());
        var second = append("第二筆", 2);
        send(post(ROOT + "/{id}/records", id), token, second).andExpect(status().isOk())
                .andExpect(jsonPath("$.issue.recordCount").value(2)).andExpect(jsonPath("$.replayed").value(false));
        send(post(ROOT + "/{id}/records", id), token, second).andExpect(status().isOk())
                .andExpect(jsonPath("$.issue.recordCount").value(2)).andExpect(jsonPath("$.replayed").value(true));
        send(post(ROOT + "/{id}/records", id), token, Map.of("text", "不可換內容", "requestId", second.get("requestId"), "expectedContentVersion", 2))
                .andExpect(status().isConflict());
        var saved = read(send(get(ROOT + "/{id}/content", id), token, null));
        assertThat(saved.get("historyText").asText()).contains("修訂後的第一筆", "【").doesNotContain("第二筆", "第一筆  ");
        assertThat(saved.get("latestText").asText()).isEqualTo("第二筆");
        send(put(ROOT + "/{id}/counter", id), token, Map.of("value", 0, "expectedCounterVersion", 2)).andExpect(status().isOk());
        send(put(ROOT + "/{id}/content/history", id), token, Map.of("text", "任意重寫本文\n", "expectedContentVersion", 3))
                .andExpect(status().isOk());
        send(get(ROOT + "/{id}", id), token, null).andExpect(jsonPath("$.recordCount").value(0));
        send(post(ROOT + "/{id}/records", id), token, append("過期頁面", 3)).andExpect(status().isConflict());
        send(get(ROOT + "/{id}/content", id), token, null).andExpect(jsonPath("$.historyText").value("任意重寫本文\n"));
    }

    @Test void validatesOwnershipUnicodeLimitsUrlsAndLiteralSearch() throws Exception {
        String token = register(), stranger = register(); long id = issue(token, "100%_思考");
        send(get(ROOT + "/{id}", id), stranger, null).andExpect(status().isNotFound());
        send(post(ROOT + "/{id}/records", id), stranger, append("他人", 0)).andExpect(status().isNotFound());
        send(post(ROOT + "/{id}/records", id), token, append("　 \n", 0)).andExpect(status().isBadRequest());
        send(post(ROOT + "/{id}/records", id), token, append("😀".repeat(10000), 0)).andExpect(status().isOk());
        send(post(ROOT + "/{id}/records", id), token, append("😀".repeat(10001), 1)).andExpect(status().isBadRequest());
        send(get(ROOT).param("keyword", "%_"), token, null).andExpect(jsonPath("$.totalElements").value(1));
        long other = issue(token, "另一個議題");
        send(post(ROOT + "/{id}/materials", id), token, material("javascript:alert(1)", 0)).andExpect(status().isBadRequest());
        var values = read(send(post(ROOT + "/{id}/materials", id), token, material("https://example.com/a?b=1", 0))
                .andExpect(status().isOk()));
        long materialId = values.get("items").get(0).get("id").asLong();
        send(put(ROOT + "/{id}/materials/{mid}", other, materialId), token, material("https://example.com/x", 0))
                .andExpect(status().isNotFound());
        send(post(ROOT + "/{id}/materials", id), token, material("https://example.com/stale", 0)).andExpect(status().isConflict());
        send(get(ROOT + "/{id}/materials", id), stranger, null).andExpect(status().isNotFound());
    }

    @Test void domainDeletionUnclassifiesAndIssueDeletionPreservesWorksAndBumpsTheirSourcesVersion() throws Exception {
        String token = register(); long domain = domain(token), id = issue(token, "開始寫文");
        send(patch(ROOT + "/{id}/info", id), token, Map.of("domainId", domain, "expectedInfoVersion", 0)).andExpect(status().isOk());
        var created = read(send(post("/api/creative-works"), token, Map.of("title", "自己的作品", "editorMode", "INTERNAL",
                "domainId", domain, "sources", List.of(Map.of("kind", "ISSUE", "issueId", id)))).andExpect(status().isOk()));
        long work = created.get("work").get("id").asLong();
        send(put("/api/creative-works/{id}/body", work), token, Map.of("body", "不隨議題刪除", "expectedVersion", 0)).andExpect(status().isOk());
        send(post(ROOT + "/{id}/materials", id), token, material("https://example.com/source", 0)).andExpect(status().isOk());
        send(post(ROOT + "/{id}/records", id), token, append("會被清理的最新內容", 0)).andExpect(status().isOk());
        send(delete("/api/thinking/domains/{id}", domain).param("expectedVersion", "0"), token, null).andExpect(status().isOk());
        send(get(ROOT + "/{id}", id), token, null).andExpect(jsonPath("$.domain").isEmpty());
        send(get("/api/creative-works/{id}", work), token, null).andExpect(jsonPath("$.work.domainId").isEmpty());
        var before = read(send(get(ROOT + "/{id}", id), token, null));
        long sourceVersion = read(send(get("/api/creative-works/{id}/sources", work), token, null)).get("version").asLong();
        send(delete(ROOT + "/{id}", id).param("expectedRowVersion", "0"), token, null).andExpect(status().isConflict());
        send(delete(ROOT + "/{id}", id).param("expectedRowVersion", before.get("rowVersion").asText()), token, null)
                .andExpect(status().isOk());
        em.flush(); em.clear();
        send(get(ROOT + "/{id}", id), token, null).andExpect(status().isNotFound());
        send(get("/api/creative-works/{id}", work), token, null).andExpect(jsonPath("$.body").value("不隨議題刪除"));
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.version").value(sourceVersion + 1))
                .andExpect(jsonPath("$.items.length()").value(0));
        assertThat(em.createQuery("select count(m) from ThinkingMaterial m where m.issue.id = :id", Long.class).setParameter("id", id).getSingleResult()).isZero();
        assertThat(em.createQuery("select count(r) from ThinkingAppendRequest r where r.issue.id = :id", Long.class).setParameter("id", id).getSingleResult()).isZero();
    }

    private Map<String, Object> append(String text, long version) {
        return Map.of("text", text, "requestId", UUID.randomUUID(), "expectedContentVersion", version);
    }
    private Map<String, Object> material(String url, long version) {
        return Map.of("material", Map.of("url", url, "label", "素材"), "expectedMaterialsVersion", version);
    }
}
