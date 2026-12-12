package com.echogallery.experiment;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import com.echogallery.support.IntegrationTestBase;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class ExperimentTemplateIntegrationTests extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ExperimentRecordRepository records;
    @Autowired ExperimentTemplateRepository templates;
    @Autowired ExperimentRepository experiments;

    @AfterEach void clean() { records.deleteAll(); templates.deleteAll(); experiments.deleteAll(); }

    @Test void templateRecordLifecyclePreservesHistoryAndChecksOwnership() throws Exception {
        String owner = register("template-owner"), stranger = register("template-stranger");
        long experimentId = experiment(owner), otherExperimentId = experiment(stranger);
        String preset = "{\"linkedTaskCardId\":null,\"topicIds\":[],\"title\":\"\",\"content\":\"\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"references\":[]}";
        var response = mvc.perform(post("/api/experiment-templates").header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"experimentId\":%d,\"method\":\"散步五分鐘\",\"preset\":%s}".formatted(experimentId, preset)))
                .andExpect(status().isCreated()).andReturn();
        long templateId = json.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(get("/api/experiment-templates/{id}", templateId).header(HttpHeaders.AUTHORIZATION, bearer(stranger))).andExpect(status().isNotFound());
        mvc.perform(post("/api/experiments/{id}/records", otherExperimentId).header(HttpHeaders.AUTHORIZATION, bearer(stranger)).contentType(MediaType.APPLICATION_JSON)
                .content(record(templateId, UUID.randomUUID()))).andExpect(status().isNotFound());
        UUID requestId = UUID.randomUUID();
        var record = mvc.perform(post("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(record(templateId, requestId))).andExpect(status().isOk()).andExpect(jsonPath("$.linkedTemplate.method").value("散步五分鐘")).andReturn();
        long recordId = json.readTree(record.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(record(templateId, requestId))).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(recordId));
        mvc.perform(get("/api/experiment-templates").header(HttpHeaders.AUTHORIZATION, bearer(owner))).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].recordCount").value(1));
        mvc.perform(delete("/api/experiment-templates/{id}", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).param("expectedVersion", "0")).andExpect(status().isConflict());
        mvc.perform(put("/api/experiment-templates/{id}", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"method\":\"散步十分鐘\",\"preset\":%s,\"expectedVersion\":0}".formatted(experimentId, preset)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recordCount").value(1));
        mvc.perform(get("/api/experiments/{id}/records/{record}", experimentId, recordId).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.linkedTemplate.method").value("散步十分鐘"));
        mvc.perform(put("/api/experiments/{id}/records/{record}", experimentId, recordId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"舊客戶端更新\",\"recordedOn\":\"2026-11-21\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"expectedVersion\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.linkedTemplate.id").value(templateId));
        mvc.perform(put("/api/experiment-templates/{id}/archive", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"value\":true,\"expectedVersion\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        mvc.perform(get("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).param("linkedTemplateId", String.valueOf(templateId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].linkedTemplate.archived").value(true));
        mvc.perform(post("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(record(templateId, UUID.randomUUID()))).andExpect(status().isConflict());
        mvc.perform(put("/api/experiment-templates/{id}/archive", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON).content("{\"value\":false,\"expectedVersion\":2}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recordCount").value(1));
        mvc.perform(delete("/api/experiments/{id}/records/{record}", experimentId, recordId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).param("expectedVersion", "1")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/experiment-templates/{id}", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).param("expectedVersion", "3")).andExpect(status().isNoContent());
    }

    @Test void removingPrefilledMethodDetachesRecordWithoutDeletingIt() throws Exception {
        String owner = register("template-detach-owner");
        long experimentId = experiment(owner);
        var template = mvc.perform(post("/api/experiment-templates").header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"method\":\"寫十分鐘\",\"preset\":{\"topicIds\":[],\"understandingNode\":false,\"methodCandidate\":false,\"references\":[]}}".formatted(experimentId)))
                .andExpect(status().isCreated()).andReturn();
        long templateId = json.readTree(template.getResponse().getContentAsString()).get("id").asLong();
        var created = mvc.perform(post("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content(record(templateId, UUID.randomUUID())))
                .andExpect(status().isOk()).andReturn();
        long recordId = json.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(put("/api/experiments/{id}/records/{record}", experimentId, recordId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"保留這筆紀錄\",\"recordedOn\":\"2026-11-21\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"expectedVersion\":0,\"clearLinkedTemplate\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.linkedTemplate").doesNotExist());
        mvc.perform(delete("/api/experiment-templates/{id}", templateId).header(HttpHeaders.AUTHORIZATION, bearer(owner)).param("expectedVersion", "0"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/experiments/{id}/records/{record}", experimentId, recordId).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").value("保留這筆紀錄"));
    }

    private String record(long template, UUID id) { return "{\"content\":\"今天散步\",\"recordedOn\":\"2026-11-21\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"requestId\":\"%s\",\"linkedTemplateId\":%d}".formatted(id, template); }
    private String register(String name) throws Exception {
        var result = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"email\":\"%s@example.com\",\"password\":\"password123\"}".formatted(name, name))).andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
    private long experiment(String token) throws Exception {
        var result = mvc.perform(post("/api/experiments").header(HttpHeaders.AUTHORIZATION, bearer(token)).contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"研究領域\"}"))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
    private String bearer(String token) { return "Bearer " + token; }
}
