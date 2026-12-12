package com.echogallery.experiment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
class ExperimentTaskIntegrationTests extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ExperimentRecordRepository records;
    @Autowired ExperimentTaskRepository tasks;
    @Autowired NourishmentFeelingRepository feelings;
    @Autowired ExperimentRepository experiments;

    @AfterEach
    void clean() {
        records.deleteAll();
        tasks.deleteAll();
        feelings.deleteAll();
        experiments.deleteAll();
    }

    @Test
    void filtersRecordsByResearchQuestionAndUnlinkedState() throws Exception {
        String owner = register("task-record-filter-owner");
        long experimentId = createExperiment(owner, "觀察運動");
        long otherExperimentId = createExperiment(owner, "其他領域");
        var taskResponse = mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"title\":\"如何喜歡運動\"}".formatted(experimentId)))
                .andExpect(status().isCreated()).andReturn();
        long taskId = json.readTree(taskResponse.getResponse().getContentAsString()).get("id").asLong();
        for (boolean linked : new boolean[] { true, false }) {
            String taskField = linked ? ",\"linkedTaskCardId\":" + taskId : "";
            mvc.perform(post("/api/experiments/{id}/records", experimentId)
                            .header(HttpHeaders.AUTHORIZATION, bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"content\":\"紀錄\",\"recordedOn\":\"2026-11-21\",\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\",\"requestId\":\""
                                    + UUID.randomUUID() + "\"" + taskField + "}"))
                    .andExpect(status().isOk());
        }
        mvc.perform(get("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("linkedTaskCardId", String.valueOf(taskId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("unlinkedTask", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/experiments/{id}/records", experimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("linkedTaskCardId", String.valueOf(taskId)).param("unlinkedTask", "true"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/experiments/{id}/records", otherExperimentId).header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("linkedTaskCardId", String.valueOf(taskId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void managesFeelingsAndKeepsArchivedFeelingUsableByExistingTask() throws Exception {
        String owner = register("feeling-owner");
        long feelingId = createFeeling(owner, "好奇", "LAKE");
        long secondId = createFeeling(owner, "掌握感", "LEAF");

        mvc.perform(put("/api/nourishment-feelings/order")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"feelingIds\":[%d,%d]}".formatted(secondId, feelingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(secondId));

        long experimentId = createExperiment(owner, "找回閱讀樂趣");
        long taskId = createTask(owner, experimentId, feelingId, "隨意讀五頁");
        mvc.perform(put("/api/nourishment-feelings/{id}/archive", feelingId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true))
                .andExpect(jsonPath("$.taskCount").value(1));

        mvc.perform(post("/api/experiment-tasks/{id}/feedback", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"POSITIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.positiveCount").value(1));

        mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"nourishmentFeelingId\":%d,\"title\":\"不可建立\",\"feelingDirection\":\"WANT\"}"
                                .formatted(experimentId, feelingId)))
                .andExpect(status().isConflict());
    }

    @Test
    void requiresFeelingAndDirectionToBeConfiguredTogether() throws Exception {
        String owner = register("task-feeling-pair-owner");
        long feelingId = createFeeling(owner, "平靜", "LAKE");
        long experimentId = createExperiment(owner, "睡前閱讀");

        mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"title\":\"讀五頁\"}".formatted(experimentId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nourishmentFeeling").doesNotExist())
                .andExpect(jsonPath("$.feelingDirection").doesNotExist());

        mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"nourishmentFeelingId\":%d,\"title\":\"缺少方向\"}"
                                .formatted(experimentId, feelingId)))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"title\":\"缺少感受\",\"feelingDirection\":\"WANT\"}"
                                .formatted(experimentId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void isolatesOwnersFiltersTasksAndRejectsStaleUndo() throws Exception {
        String owner = register("task-owner");
        String stranger = register("task-stranger");
        long feelingId = createFeeling(owner, "成就感", "AMBER");
        long experimentId = createExperiment(owner, "完成小作品");
        long taskId = createTask(owner, experimentId, feelingId, "寫三百字");

        mvc.perform(get("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .param("experimentId", String.valueOf(experimentId))
                        .param("feelingId", String.valueOf(feelingId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(taskId));

        var first = mvc.perform(post("/api/experiment-tasks/{id}/feedback", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"POSITIVE\"}"))
                .andExpect(status().isOk()).andReturn();
        long firstVersion = json.readTree(first.getResponse().getContentAsString()).get("version").asLong();
        var second = mvc.perform(post("/api/experiment-tasks/{id}/feedback", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"NEUTRAL\",\"previousOutcome\":\"POSITIVE\",\"expectedVersion\":%d}"
                                .formatted(firstVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.positiveCount").value(0))
                .andExpect(jsonPath("$.neutralCount").value(1))
                .andReturn();
        long secondVersion = json.readTree(second.getResponse().getContentAsString()).get("version").asLong();

        mvc.perform(post("/api/experiment-tasks/{id}/feedback/undo", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"NEUTRAL\",\"expectedVersion\":%d}".formatted(firstVersion)))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/experiment-tasks/{id}/feedback/undo", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"NEUTRAL\",\"expectedVersion\":%d}".formatted(secondVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.neutralCount").value(0));
    }

    @Test
    void listsRecentlyUpdatedTasksFirstAfterFeedback() throws Exception {
        String owner = register("task-order-owner");
        long feelingId = createFeeling(owner, "平靜", "MIST");
        long experimentId = createExperiment(owner, "晚間閱讀");
        long firstTaskId = createTask(owner, experimentId, feelingId, "先建立的任務");
        long secondTaskId = createTask(owner, experimentId, feelingId, "後建立的任務");

        mvc.perform(post("/api/experiment-tasks/{id}/feedback", firstTaskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"POSITIVE\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(firstTaskId))
                .andExpect(jsonPath("$.content[1].id").value(secondTaskId));
        mvc.perform(get("/api/experiments/{experimentId}/tasks", experimentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(firstTaskId));
    }

    @Test
    void deletingTaskKeepsRecordAndClearsItsOptionalLinkedTask() throws Exception {
        String owner = register("task-source-owner");
        long feelingId = createFeeling(owner, "平靜", "MIST");
        long experimentId = createExperiment(owner, "晚間散步");
        long taskId = createTask(owner, experimentId, feelingId, "走到巷口再回來");
        String recordBody = mvc.perform(post("/api/experiments/{experimentId}/records", experimentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"走完比較安定\",\"recordedOn\":\"2026-11-29\","
                                + "\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\","
                                + "\"linkedTaskCardId\":%d,\"requestId\":\"%s\"}"
                                        .formatted(taskId, UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedTaskCard.id").value(taskId))
                .andExpect(jsonPath("$.linkedTaskCard.nourishmentFeelingName").value("平靜"))
                .andReturn().getResponse().getContentAsString();
        long recordId = json.readTree(recordBody).get("id").asLong();

        mvc.perform(delete("/api/experiment-tasks/{id}", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isNoContent());

        assertThat(records.findById(recordId)).isPresent();
        mvc.perform(get("/api/experiments/{experimentId}/records/{recordId}", experimentId, recordId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linkedTaskCard").doesNotExist());
    }

    @Test
    void rejectsLinkedTaskFromAnotherExperiment() throws Exception {
        String owner = register("task-record-owner");
        long feelingId = createFeeling(owner, "好奇", "LAVENDER");
        long firstExperiment = createExperiment(owner, "第一個實驗");
        long secondExperiment = createExperiment(owner, "第二個實驗");
        long taskId = createTask(owner, firstExperiment, feelingId, "觀察一件小事");

        mvc.perform(post("/api/experiments/{experimentId}/records", secondExperiment)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"不應寫入\",\"recordedOn\":\"2026-11-29\","
                                + "\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\","
                                + "\"linkedTaskCardId\":%d,\"requestId\":\"%s\"}"
                                        .formatted(taskId, UUID.randomUUID())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listsOnlyRecordsLinkedToTheRequestedTask() throws Exception {
        String owner = register("task-record-list-owner");
        String stranger = register("task-record-list-stranger");
        long feelingId = createFeeling(owner, "平靜", "LAKE");
        long experimentId = createExperiment(owner, "任務紀錄統計");
        long taskId = createTask(owner, experimentId, feelingId, "閱讀一章");
        long otherTaskId = createTask(owner, experimentId, feelingId, "散步十分鐘");

        mvc.perform(post("/api/experiments/{experimentId}/records", experimentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"content\":\"任務一的紀錄\",\"recordedOn\":\"2026-12-01\","
                                + "\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\","
                                + "\"linkedTaskCardId\":%d,\"requestId\":\"%s\"}")
                                        .formatted(taskId, UUID.randomUUID())))
                .andExpect(status().isOk());
        mvc.perform(post("/api/experiments/{experimentId}/records", experimentId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(("{\"content\":\"另一任務的紀錄\",\"recordedOn\":\"2026-12-02\","
                                + "\"understandingNode\":false,\"methodCandidate\":false,\"highlight\":\"GENERAL\","
                                + "\"linkedTaskCardId\":%d,\"requestId\":\"%s\"}")
                                        .formatted(otherTaskId, UUID.randomUUID())))
                .andExpect(status().isOk());

        mvc.perform(get("/api/experiment-tasks/{id}/records", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].content").value("任務一的紀錄"));
        mvc.perform(get("/api/experiment-tasks/{id}/records", taskId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(stranger)))
                .andExpect(status().isNotFound());
    }

    private String register(String username) throws Exception {
        String body = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                new Registration(username, username + "@example.com", "password123"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("token").asText();
    }

    private long createExperiment(String token, String title) throws Exception {
        String body = mvc.perform(post("/api/experiments")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"%s\"}".formatted(title)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private long createFeeling(String token, String name, String color) throws Exception {
        String body = mvc.perform(post("/api/nourishment-feelings")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"%s\",\"colorKey\":\"%s\"}".formatted(name, color)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private long createTask(String token, long experimentId, long feelingId, String title) throws Exception {
        String body = mvc.perform(post("/api/experiment-tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"experimentId\":%d,\"nourishmentFeelingId\":%d,\"title\":\"%s\",\"feelingDirection\":\"WANT\"}"
                                .formatted(experimentId, feelingId, title)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("id").asLong();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record Registration(String username, String email, String password) {
    }
}
