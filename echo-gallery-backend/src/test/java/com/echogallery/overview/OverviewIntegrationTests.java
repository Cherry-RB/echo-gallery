package com.echogallery.overview;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.echogallery.support.IntegrationTestBase;

import tools.jackson.databind.ObjectMapper;

/** 探索總覽只讀取探索紀錄與本地素材，不查詢收藏內容。 */
@AutoConfigureMockMvc
class OverviewIntegrationTests extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    @Test
    void readsStudioRecordsAndGenericMaterialsWithoutCollectionMetrics() throws Exception {
        String token = register("overview-record-owner");
        long experimentId = createExperiment(token);
        long cardId = createCard(token);
        jdbc.update("update cards set created_at = ? where id = ?", OffsetDateTime.now().minusDays(60), cardId);
        long recordId = createRecord(token, experimentId);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/experiments/{e}/records/{r}", experimentId, recordId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("content", "新的觀察", "recordedOn", "2026-11-22", "understandingNode", false, "methodCandidate", false, "highlight", "GENERAL", "expectedVersion", 0,
                                "references", java.util.List.of(java.util.Map.of("url", "https://example.com/card/" + cardId, "label", "泛用素材"))))))
                .andExpect(status().isOk());

        mvc.perform(get("/api/overview/current").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeExperimentCount").value(1))
                .andExpect(jsonPath("$.todayReturnPoolCount").doesNotExist())
                .andExpect(jsonPath("$.experimentTries[0].experimentId").value(experimentId))
                .andExpect(jsonPath("$.experimentTries[0].summary").value("新的觀察"))
                .andExpect(jsonPath("$.experimentTries[0].explorationRecordCount").value(1));
        mvc.perform(get("/api/overview/recent").param("periodDays", "30")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.flow").doesNotExist())
                .andExpect(jsonPath("$.period.recentExperimentMaterials[0].url").value("https://example.com/card/" + cardId))
                .andExpect(jsonPath("$.period.recentExperimentMaterials[0].cardId").doesNotExist())
                .andExpect(jsonPath("$.period.recentExperimentMaterials[0].experimentId").value(experimentId));
    }

    private String register(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(new Registration(username, username + "@example.com", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private long createExperiment(String token) throws Exception {
        String body = mvc.perform(post("/api/experiments").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"首頁紀錄實驗\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private long createCard(String token) throws Exception {
        String body = mvc.perform(post("/api/cards").header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"type\":\"note\",\"title\":\"首頁參考卡\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private long createRecord(String token, long experimentId) throws Exception {
        String body = mvc.perform(post("/api/experiments/{experimentId}/records", experimentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"新的觀察\",\"recordedOn\":\"2026-11-22\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"requestId\":\"%s\"}"
                                .formatted(UUID.randomUUID())))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record Registration(String username, String email, String password) {}
}
