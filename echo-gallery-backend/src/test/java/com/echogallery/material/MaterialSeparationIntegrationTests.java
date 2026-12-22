package com.echogallery.material;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import com.echogallery.support.IntegrationTestBase;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
@Transactional
class MaterialSeparationIntegrationTests extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired Clock clock;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    void internationalizedMaterialUrlsRoundTripAcrossAllMaterialParents() throws Exception {
        String token = register();
        String url = "https://例子.測試:8443/文章?from=all&theme=中文&theme=all&encoded=%2F+a#段落";
        long experiment = create(token, "/api/experiments", Map.of("title", "中文素材研究"));
        long record = create(token, "/api/experiments/" + experiment + "/records", recordInput(List.of(material(url))));
        long template = create(token, "/api/experiment-templates", Map.of(
                "experimentId", experiment, "method", "回看中文素材", "preset", Map.of(
                        "topicIds", List.of(), "understandingNode", false, "methodCandidate", false,
                        "highlight", "GENERAL", "references", List.of(material(url)))));
        long work = create(token, "/api/creative-works", Map.of("title", "中文素材作品", "editorMode", "INTERNAL",
                "sources", List.of(Map.of("kind", "LINK", "material", material(url)))));
        long treasure = create(token, "/api/treasures", Map.of("title", "中文素材展品",
                "acquiredOn", LocalDate.now(clock).toString(), "materials", List.of(material(url))));
        send(post("/api/treasures/{id}/yields", treasure), token, Map.of("title", "中文素材收益",
                "occurredOn", LocalDate.now(clock).toString(), "material", material(url))).andExpect(status().isOk());

        entityManager.flush();
        entityManager.clear();
        send(get("/api/experiments/{e}/records/{r}/references", experiment, record), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].url").value(url));
        send(get("/api/experiment-templates/{id}", template), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.preset.references[0].url").value(url));
        send(get("/api/creative-works/{id}/sources", work), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].material.url").value(url));
        send(get("/api/treasures/{id}", treasure), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.materials[0].url").value(url));
        send(get("/api/treasures/{id}/yields", treasure), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].material.url").value(url));
    }

    @Test
    void recordMaterialsKeepIdentityAndAdvanceParentVersionWithoutChangingText() throws Exception {
        String token = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "素材研究"));
        var record = read(send(post("/api/experiments/{id}/records", experiment), token, recordInput(List.of(material("https://example.com/source?a=1#part")))));
        long id = record.get("id").asLong();
        var first = read(send(get("/api/experiments/{e}/records/{r}/references", experiment, id), token, null)).get(0);
        var edit = recordInput(List.of(Map.of("id", first.get("id").asLong(), "url", first.get("url").asText(), "label", "素材", "note", "修改用途")));
        edit.put("expectedVersion", record.get("version").asLong());
        var updated = read(send(put("/api/experiments/{e}/records/{r}", experiment, id), token, edit));
        assertThat(updated.get("version").asLong()).isEqualTo(record.get("version").asLong() + 1);
        var saved = read(send(get("/api/experiments/{e}/records/{r}/references", experiment, id), token, null)).get(0);
        assertThat(saved.get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(saved.get("createdAt").asText()).isEqualTo(first.get("createdAt").asText());
        assertThat(saved.get("note").asText()).isEqualTo("修改用途");
        assertThat(saved.has("cardId")).isFalse();
        send(put("/api/experiments/{e}/records/{r}", experiment, id), token, edit).andExpect(status().isConflict());
        send(post("/api/experiments/{e}/records/{r}/references", experiment, id), token, material("https://example.com")).andExpect(status().isGone());
    }

    @Test
    void worksVersionTheirOwnSourcesAndKeepRecordDeletionProtection() throws Exception {
        String token = register(), another = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "來源研究"));
        long record = read(send(post("/api/experiments/{id}/records", experiment), token, recordInput(List.of()))).get("id").asLong();
        long work = create(token, "/api/creative-works", Map.of("title", "作品", "editorMode", "INTERNAL"));
        String path = "/api/creative-works/" + work + "/sources";
        var added = read(send(post(path), token, Map.of("expectedVersion", 0, "sources", List.of(Map.of("kind", "LINK", "material", material("https://example.com/card/75"))))));
        long source = added.get("items").get(0).get("id").asLong();
        assertThat(added.get("version").asLong()).isEqualTo(1);
        send(put(path + "/" + source), token, Map.of("expectedVersion", 1, "material", Map.of("url", "https://example.com/card/75", "note", "新備註")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        send(put(path + "/" + source), token, Map.of("expectedVersion", 1, "material", material("https://example.com/stale"))).andExpect(status().isConflict());
        send(get(path), another, null).andExpect(status().isNotFound());
        var joined = read(send(post(path), token, Map.of("expectedVersion", 2, "sources", List.of(Map.of("kind", "RECORD", "recordId", record)))));
        long recordSource = joined.get("items").get(0).get("id").asLong();
        send(post(path), token, Map.of("expectedVersion", 3, "sources", List.of(Map.of("kind", "RECORD", "recordId", record))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3)).andExpect(jsonPath("$.items.length()").value(2));
        send(delete("/api/experiments/{e}/records/{r}", experiment, record).param("expectedVersion", "0"), token, null).andExpect(status().isConflict());
        send(delete(path + "/" + recordSource).param("expectedVersion", "3"), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(4));
        send(delete("/api/experiments/{e}/records/{r}", experiment, record).param("expectedVersion", "0"), token, null).andExpect(status().isNoContent());
        send(get("/api/creative-works/{id}", work), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.bodyVersion").value(0));
    }

    @Test
    void deletingCardsKeepsIndependentRecordWorkTreasureAndYieldLinks() throws Exception {
        String token = register();
        long card = create(token, "/api/cards", Map.of("title", "原卡片", "type", "note", "content", "原內容", "tags", List.of()));
        String url = "https://echo-gallery-frontend.onrender.com/card/" + card;
        long experiment = create(token, "/api/experiments", Map.of("title", "獨立研究"));
        long record = read(send(post("/api/experiments/{id}/records", experiment), token, recordInput(List.of(material(url))))).get("id").asLong();
        long work = create(token, "/api/creative-works", Map.of("title", "獨立作品", "editorMode", "INTERNAL", "sources", List.of(Map.of("kind", "LINK", "material", material(url)))));
        long treasure = create(token, "/api/treasures", Map.of("title", "成果", "acquiredOn", LocalDate.now(clock).toString(), "materials", List.of(material(url))));
        send(post("/api/treasures/{id}/yields", treasure), token, Map.of("title", "收益", "description", "收益自己的說明", "occurredOn", LocalDate.now(clock).toString(), "material", material(url))).andExpect(status().isOk());
        send(delete("/api/cards/{id}", card), token, null).andExpect(status().isOk());
        send(get("/api/experiments/{e}/records/{r}/references", experiment, record), token, null).andExpect(status().isOk()).andExpect(jsonPath("$[0].url").value(url));
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].material.url").value(url));
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.materials[0].url").value(url));
        send(get("/api/treasures/{id}/yields", treasure), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].material.url").value(url)).andExpect(jsonPath("$.content[0].description").value("收益自己的說明"));
    }

    @Test
    void treasureAndYieldChangesRejectStaleVersionsIncludingAutomaticSourceDetach() throws Exception {
        String token = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "來源實驗"));
        long treasure = create(token, "/api/treasures", Map.of("title", "成果", "acquiredOn", LocalDate.now(clock).toString(), "sourceExperimentId", experiment));
        send(put("/api/treasures/{id}/sources", treasure), token, Map.of("expectedSourcesVersion", 0, "materials", List.of(material("https://example.com/source")), "sourceExperimentId", experiment, "sourceTreasureIds", List.of()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sourcesVersion").value(1));
        send(put("/api/treasures/{id}/sources", treasure), token, Map.of("expectedSourcesVersion", 0, "materials", List.of(), "sourceTreasureIds", List.of())).andExpect(status().isConflict());
        entityManager.flush();
        entityManager.clear();
        send(delete("/api/experiments/{id}", experiment), token, null).andExpect(status().isNoContent());
        entityManager.flush();
        entityManager.clear();
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.sourcesVersion").value(2));
        var input = new HashMap<String, Object>(Map.of("title", "新用途", "description", "原收益說明", "occurredOn", LocalDate.now(clock).toString(), "material", material("https://example.com/yield")));
        long yield = read(send(post("/api/treasures/{id}/yields", treasure), token, input)).get("id").asLong();
        input.put("expectedVersion", 0);
        input.put("material", Map.of("url", "https://example.com/yield", "note", "素材自己的說明"));
        send(put("/api/treasures/{id}/yields/{y}", treasure, yield), token, input).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        send(put("/api/treasures/{id}/yields/{y}", treasure, yield), token, input).andExpect(status().isConflict());
        send(delete("/api/treasures/{id}/yields/{y}", treasure, yield).param("expectedVersion", "0"), token, null).andExpect(status().isConflict());
        send(delete("/api/treasures/{id}/yields/{y}", treasure, yield).param("expectedVersion", "1"), token, null).andExpect(status().isNoContent());
    }

    @Test
    void retiredCardFieldsAreRejectedInsteadOfSilentlyLosingSources() throws Exception {
        String token = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "素材契約"));
        var record = recordInput(List.of(Map.of("kind", "CARD", "cardId", 1)));
        send(post("/api/experiments/{id}/records", experiment), token, record).andExpect(status().isBadRequest());
        send(post("/api/treasures"), token, Map.of("title", "舊契約", "acquiredOn", LocalDate.now(clock).toString(), "sourceCardIds", List.of(1))).andExpect(status().isBadRequest());
        long treasure = create(token, "/api/treasures", Map.of("title", "成果", "acquiredOn", LocalDate.now(clock).toString()));
        send(post("/api/treasures/{id}/yields", treasure), token, Map.of("title", "舊收益", "occurredOn", LocalDate.now(clock).toString(), "relatedCardId", 1)).andExpect(status().isBadRequest());
    }

    @Test
    void standaloneTopicWritesAdvanceRecordVersionAndRejectStaleEdits() throws Exception {
        String token = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "主題版本"));
        long record = read(send(post("/api/experiments/{id}/records", experiment), token, recordInput(List.of()))).get("id").asLong();
        String path = "/api/experiments/" + experiment + "/records/" + record;
        send(put(path + "/topics"), token, Map.of("topicIds", List.of(), "expectedVersion", 0)).andExpect(status().isOk());
        send(get(path), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        send(put(path + "/topics"), token, Map.of("topicIds", List.of(), "expectedVersion", 0)).andExpect(status().isConflict());
    }

    @Test
    void recordCandidatesFilterBeforePaginationAndTreatWildcardsLiterally() throws Exception {
        String token = register();
        long experiment = create(token, "/api/experiments", Map.of("title", "紀錄搜尋"));
        var matching = recordInput(List.of());
        matching.put("title", "完成率 100%_記錄");
        long record = read(send(post("/api/experiments/{id}/records", experiment), token, matching)).get("id").asLong();
        send(post("/api/experiments/{id}/records", experiment), token, recordInput(List.of())).andExpect(status().isOk());
        send(get("/api/creative-works/candidates").param("kind", "RECORD").param("experimentId", Long.toString(experiment))
                .param("keyword", "%_").param("size", "1"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].recordId").value(record));
        send(get("/api/creative-works/candidates").param("kind", "RECORD").param("experimentId", Long.toString(experiment)), register(), null)
                .andExpect(status().isNotFound());
    }

    @Test
    void retiredFeaturesRequireAuthenticationAndReturnGoneWithoutOldTables() throws Exception {
        String token = register();
        for (String path : List.of("/api/goals", "/api/goals/1", "/api/goal-board", "/api/goal-associations", "/api/goal-reminders", "/api/issues", "/api/issues/1", "/api/issue-updates/recent", "/api/cards/1/issues", "/api/cards/1/experiment-record-references", "/api/experiments/1/records/from-card")) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            send(get(path), token, null).andExpect(status().isGone());
        }
    }

    private Map<String, Object> recordInput(List<?> references) {
        return new HashMap<>(Map.of("title", "探索紀錄", "recordedOn", LocalDate.now(clock).toString(), "understandingNode", false, "methodCandidate", false, "highlight", "GENERAL", "requestId", UUID.randomUUID().toString(), "topicIds", List.of(), "references", references));
    }
    private Map<String, Object> material(String url) { return Map.of("url", url, "label", "素材", "note", "素材用途"); }
    private String register() throws Exception {
        String key = UUID.randomUUID().toString();
        return read(mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("username", "material-" + key.substring(0, 8), "email", key + "@example.com", "password", "password123"))))).get("token").asText();
    }
    private long create(String token, String path, Object body) throws Exception {
        var result = read(send(post(path), token, body));
        return result.has("work") ? result.get("work").get("id").asLong() : result.get("id").asLong();
    }
    private org.springframework.test.web.servlet.ResultActions send(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return mvc.perform(request);
    }
    private JsonNode read(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        result.andExpect(status().is2xxSuccessful());
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
