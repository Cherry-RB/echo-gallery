package com.echogallery.work;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.*;
import java.util.*;
import org.springframework.asm.ClassReader;
import org.springframework.asm.ClassVisitor;
import org.springframework.asm.ClassWriter;
import org.springframework.asm.Opcodes;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import com.echogallery.support.IntegrationTestBase;
import com.echogallery.card.*;
import com.echogallery.thinking.*;
import com.echogallery.user.UserRepository;
import com.echogallery.demo.DemoSessionService;
import tools.jackson.databind.*;

@AutoConfigureMockMvc @Transactional
class WorkIntegrationTests extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired CreativeWorkRepository works;
    @Autowired WorkSourceRepository sources;
    @Autowired CardRepository cards;
    @Autowired UserRepository users;
    @Autowired ThinkingDomainRepository experiments;
    @Autowired ThinkingIssueRepository records;
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired DemoSessionService demo;
    @Autowired Clock clock;
    private static final String ROOT = "/api/creative-works";

    @Test void filtersMultipleExperimentsAndStagesBeforePaginationWithoutLeakingOwners() throws Exception {
        String token = register(); long first = create(token, "寫作作品"), second = create(token, "工程作品");
        long unassigned = create(token, "無歸屬"), excluded = create(token, "其他階段");
        var user = works.findById(first).orElseThrow().getUser();
        var writing = new ThinkingDomain(); writing.setCreatedAt(ZonedDateTime.now(clock)); writing.setUpdatedAt(ZonedDateTime.now(clock)); writing.setUser(user); writing.setName("寫作"); writing = experiments.saveAndFlush(writing);
        var engineering = new ThinkingDomain(); engineering.setCreatedAt(ZonedDateTime.now(clock)); engineering.setUpdatedAt(ZonedDateTime.now(clock)); engineering.setUser(user); engineering.setName("工程"); engineering = experiments.saveAndFlush(engineering);
        send(put(ROOT + "/{id}", first), token, Map.of("title", "寫作作品", "editorMode", "INTERNAL", "domainId", writing.getId())).andExpect(status().isOk());
        send(put(ROOT + "/{id}", second), token, Map.of("title", "工程作品", "editorMode", "INTERNAL", "domainId", engineering.getId())).andExpect(status().isOk());
        send(put(ROOT + "/{id}/stage", second), token, Map.of("stage", "REVISING")).andExpect(status().isOk());
        send(put(ROOT + "/{id}/stage", excluded), token, Map.of("stage", "SHAREABLE")).andExpect(status().isOk());
        create(register(), "其他帳號");
        String ids = writing.getId() + "," + engineering.getId();
        send(get(ROOT).param("domainIds", ids).param("stages", "WORKING,REVISING").param("size", "1"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.content.length()").value(1));
        send(get(ROOT).param("domainIds", ids).param("unassigned", "true").param("stages", "WORKING,REVISING"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3));
        send(get(ROOT).param("domainId", writing.getId().toString()).param("stage", "WORKING"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(first)).andExpect(jsonPath("$.totalElements").value(1));
        send(get(ROOT).param("unassigned", "true").param("stages", "WORKING"), token, null)
                .andExpect(jsonPath("$.content[0].id").value(unassigned)).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test void summariesCountUnicodeCharactersAndCurrentOverviewCountsOnlyOwnedActiveWorks() throws Exception {
        String token = register();
        long internal = create(token, "內建稿件"), external = create(token, "外部稿件");
        create(register(), "其他人的作品");
        send(get(ROOT + "/{id}", internal), token, null).andExpect(jsonPath("$.work.characterCount").value(0));
        send(put(ROOT + "/{id}/body", internal), token, Map.of("body", "# 文😀\n", "expectedVersion", 0))
                .andExpect(status().isOk());
        send(get(ROOT), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(internal))
                .andExpect(jsonPath("$.content[0].characterCount").value(5))
                .andExpect(jsonPath("$.content[0].body").doesNotExist());
        send(put(ROOT + "/{id}", external), token, Map.of("title", "外部稿件", "editorMode", "EXTERNAL"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.work.characterCount").isEmpty());
        send(get("/api/overview/current"), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.workCount").value(2));
        send(put(ROOT + "/{id}/archive", internal), token, null).andExpect(status().isOk());
        send(get("/api/overview/current"), token, null).andExpect(jsonPath("$.workCount").value(1));
        send(put(ROOT + "/{id}/restore", internal), token, null).andExpect(status().isOk());
        send(delete(ROOT + "/{id}", external), token, null).andExpect(status().isNoContent());
        send(get("/api/overview/current"), token, null).andExpect(jsonPath("$.workCount").value(1));
        send(delete(ROOT + "/{id}", internal), token, null).andExpect(status().isNoContent());
        send(get("/api/overview/current"), token, null).andExpect(jsonPath("$.workCount").value(0));
    }

    @Test void savesExactlyAndRejectsStalePagesWithoutPolling() throws Exception {
        String token = register(); long id = create(token, "正文測試");
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "原文  \n", "expectedVersion", 0))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bodyVersion").value(1));
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "原文  \n", "expectedVersion", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bodyVersion").value(1));
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "舊頁覆寫", "expectedVersion", 0)).andExpect(status().isConflict());
        send(get(ROOT + "/{id}", id), token, null).andExpect(jsonPath("$.body").value("原文  \n"));
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "", "expectedVersion", 1)).andExpect(jsonPath("$.bodyVersion").value(2));
        send(put(ROOT + "/{id}/archive", id), token, null).andExpect(status().isOk());
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "封存不可寫", "expectedVersion", 2)).andExpect(status().isConflict());
        send(put(ROOT + "/{id}/restore", id), token, null).andExpect(status().isOk());
        send(put(ROOT + "/{id}", id), token, Map.of("title", "外部", "editorMode", "EXTERNAL", "externalUrl", "https://example.com/file")).andExpect(status().isOk());
        send(put(ROOT + "/{id}/body", id), token, Map.of("body", "外部作品的主專注", "expectedVersion", 2)).andExpect(status().isOk());
        send(put(ROOT + "/{id}", id), token, Map.of("title", "外部", "editorMode", "INTERNAL", "externalUrl", "javascript:alert(1)")).andExpect(status().isBadRequest());
    }
    @Test void sectionsSaveIndependentlyAndProtectOwnersAndVersions() throws Exception {
        String token = register(), other = register(); long id = create(token, "三區作品");
        send(put(ROOT + "/{id}/sections/IDEAS", id), token, Map.of("body", "# 構思\n  原樣", "expectedVersion", 0)).andExpect(status().isOk()).andExpect(jsonPath("$.bodyVersion").value(1));
        send(put(ROOT + "/{id}/sections/MANUSCRIPT", id), token, Map.of("body", "稿件", "expectedVersion", 0)).andExpect(status().isOk());
        String longText = "長".repeat(500_001) + "\n";
        send(put(ROOT + "/{id}/sections/MANUSCRIPT", id), token, Map.of("body", longText, "expectedVersion", 1)).andExpect(status().isOk()).andExpect(jsonPath("$.body").value(longText));
        send(put(ROOT + "/{id}/sections/IDEAS", id), token, Map.of("body", "過期", "expectedVersion", 0)).andExpect(status().isConflict());
        send(put(ROOT + "/{id}/sections/FOCUS", id), other, Map.of("body", "其他人", "expectedVersion", 0)).andExpect(status().isNotFound());
        send(get(ROOT + "/{id}", id), token, null).andExpect(jsonPath("$.body").value("")).andExpect(jsonPath("$.ideas").value("# 構思\n  原樣")).andExpect(jsonPath("$.manuscript").value(longText));
    }
    @Test void sourcesRemainIndependentAndDeleteSafely() throws Exception {
        String token = register(); long work = create(token, "泛用素材");
        var user = works.findById(work).orElseThrow().getUser();
        var card = cards.saveAndFlush(Card.builder().user(user).title("封存素材").type("note").content("卡片全文").isArchived(true).build());
        var exp = new ThinkingDomain(); exp.setCreatedAt(ZonedDateTime.now(clock)); exp.setUpdatedAt(ZonedDateTime.now(clock)); exp.setUser(user); exp.setName("來源實驗"); exp = experiments.saveAndFlush(exp);
        String url = "https://example.com/card/" + card.getId();
        var payload = Map.of("expectedVersion", 0, "sources", List.of(Map.of("kind", "LINK", "material", Map.of("url", url))));
        send(post(ROOT + "/{id}/sources", work), token, payload).andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1));
        send(post(ROOT + "/{id}/sources", work), token, payload).andExpect(status().isConflict());
        send(get(ROOT + "/candidates").param("kind", "ISSUE"), token, null).andExpect(status().isOk());
        send(get(ROOT + "/usages").param("cardIds", card.getId().toString()), token, null).andExpect(status().isGone());
        send(put(ROOT + "/{id}", work), token, Map.of("title", "泛用素材", "editorMode", "INTERNAL", "domainId", exp.getId())).andExpect(status().isOk());
        send(put(ROOT + "/{id}/body", work), token, Map.of("body", "作品自己的內容", "expectedVersion", 0)).andExpect(status().isOk());
        em.flush(); em.clear();
        cards.delete(card); experiments.delete(exp); em.flush(); em.clear();
        assertThat(sources.findByWorkIdOrderByIdDesc(work)).hasSize(1);
        send(get(ROOT + "/{id}/sources", work), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].material.url").value(url));
        send(get(ROOT + "/{id}", work), token, null).andExpect(jsonPath("$.work.domainId").isEmpty()).andExpect(jsonPath("$.body").value("作品自己的內容"));
    }
    @Test void temporaryRecordsCannotBeAddedToWorkSources() throws Exception {
        String token = register(); long work = create(token, "紀錄來源");
        send(get(ROOT + "/candidates").param("kind", "ISSUE"), token, null).andExpect(status().isOk());
        send(post(ROOT + "/{id}/sources", work), token, Map.of("expectedVersion", 0, "sources", List.of(Map.of("kind", "ISSUE", "issueId", 999L))))
                .andExpect(status().isBadRequest());
        send(get(ROOT + "/{id}/sources", work), token, null).andExpect(jsonPath("$.items.length()").value(0));
    }
    @Test void namedQueriesBindWithoutCompilerParameterNamesAndKeepOwnerIsolation() throws Exception {
        String token = register(), otherToken = register();
        long workId = create(token, "引用綁定測試"), otherWorkId = create(otherToken, "其他帳號作品");
        var work = works.findById(workId).orElseThrow();
        var otherWork = works.findById(otherWorkId).orElseThrow();
        var record = sourceRecord(work.getUser(), "隔離來源紀錄");
        var otherRecord = sourceRecord(otherWork.getUser(), "其他帳號來源紀錄");
        var source = new WorkSource(); source.setWork(work); source.setKind(WorkSource.Kind.ISSUE); source.setIssue(record); sources.saveAndFlush(source);
        var otherSource = new WorkSource(); otherSource.setWork(otherWork); otherSource.setKind(WorkSource.Kind.ISSUE); otherSource.setIssue(otherRecord); sources.saveAndFlush(otherSource);
        Long owner = work.getUser().getId();
        var sourceType = withoutParameterNames(WorkSourceRepository.class);
        var workType = withoutParameterNames(CreativeWorkRepository.class);
        var sourceFactory = new JpaRepositoryFactory(em);
        sourceFactory.setBeanClassLoader(sourceType.getClassLoader());
        var workFactory = new JpaRepositoryFactory(em);
        workFactory.setBeanClassLoader(workType.getClassLoader());
        var sourceRepository = sourceFactory.getRepository(sourceType);
        var workRepository = workFactory.getRepository(workType);
        var selected = (List<?>) sourceType.getMethod("issueUsages", Long.class, List.class)
                .invoke(sourceRepository, owner, List.of(record.getId(), otherRecord.getId()));
        assertThat(selected).hasSize(1);
        assertThat(((WorkSource) selected.getFirst()).getWork().getId()).isEqualTo(workId);
        assertThat((List<?>) sourceType.getMethod("issueUsages", Long.class, List.class)
                .invoke(sourceRepository, owner, List.of(otherRecord.getId()))).isEmpty();
        send(get(ROOT + "/usages").param("issueIds", record.getId() + "," + otherRecord.getId()), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].issueId").value(record.getId())).andExpect(jsonPath("$[0].workId").value(workId));
        sourceType.getMethod("deleteOwner", Long.class).invoke(sourceRepository, owner);
        workType.getMethod("deleteOwner", Long.class).invoke(workRepository, owner);
        em.flush(); em.clear();
        assertThat(works.existsById(workId)).isFalse();
        assertThat(works.existsById(otherWorkId)).isTrue();
        assertThat(sources.findByWorkIdOrderByIdDesc(workId)).isEmpty();
        assertThat(sources.findByWorkIdOrderByIdDesc(otherWorkId)).hasSize(1);
        assertThat(records.existsById(record.getId())).isTrue();
    }

    private ThinkingIssue sourceRecord(com.echogallery.user.User owner, String title) {
        var issue = new ThinkingIssue(); issue.setUser(owner); issue.setTitle(title);
        issue.setLatestText("來源紀錄內容"); issue.setLatestCreatedAt(ZonedDateTime.now(clock));
        issue.setCreatedAt(ZonedDateTime.now(clock)); issue.setUpdatedAt(ZonedDateTime.now(clock));
        return records.saveAndFlush(issue);
    }
    // 重用既有 ASM 測試方式，驗證 IDE 未使用 -parameters 時的真實查詢與清理行為。
    private Class<?> withoutParameterNames(Class<?> repository) throws Exception {
        byte[] bytecode;
        try (var input = repository.getResourceAsStream("/" + repository.getName().replace('.', '/') + ".class")) {
            if (input == null) throw new java.io.IOException("找不到 Repository bytecode");
            var reader = new ClassReader(input);
            var writer = new ClassWriter(0);
            reader.accept(new ClassVisitor(Opcodes.ASM9, writer) {}, ClassReader.SKIP_DEBUG);
            bytecode = writer.toByteArray();
        }
        class IsolatedLoader extends ClassLoader {
            IsolatedLoader() { super(repository.getClassLoader()); }
            Class<?> define() { return defineClass(repository.getName(), bytecode, 0, bytecode.length); }
        }
        var isolated = new IsolatedLoader().define();
        for (var method : isolated.getDeclaredMethods()) {
            for (var parameter : method.getParameters()) assertThat(parameter.isNamePresent()).isFalse();
        }
        return isolated;
    }
    @Test void foreignOwnersCannotReadWriteOrAttach() throws Exception {
        String a = register(), b = register(); long work = create(a, "私人作品"), other = create(b, "他人作品");
        send(get(ROOT + "/{id}", work), b, null).andExpect(status().isNotFound());
        send(delete(ROOT + "/{id}", work), b, null).andExpect(status().isNotFound());
        var record = sourceRecord(works.findById(other).orElseThrow().getUser(), "私有紀錄");
        send(post(ROOT + "/{id}/sources", work), a, Map.of("expectedVersion", 0, "sources", List.of(Map.of("kind", "ISSUE", "issueId", record.getId())))).andExpect(status().isBadRequest());
        assertThat(works.count()).isEqualTo(2);
        send(get(ROOT + "/candidates").param("kind", "CARD"), a, null).andExpect(status().isGone());
    }
    @Test void newTreasureAndUnlinkKeepIndependentLifecycles() throws Exception {
        String token = register(); long work = create(token, "獨立成果");
        send(put(ROOT + "/{id}/stage", work), token, Map.of("stage", "SHAREABLE")).andExpect(status().isOk());
        long treasure = json(send(post(ROOT + "/{id}/treasure", work), token, Map.of("title", "獨立成果", "acquiredOn", LocalDate.now(clock).toString())).andExpect(status().isOk())).get("work").get("treasureId").asLong();
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(jsonPath("$.rank").value("STONE"));
        send(put(ROOT + "/{id}/stage", work), token, Map.of("stage", "REVISING")).andExpect(status().isOk());
        send(delete(ROOT + "/{id}/treasure", work), token, null).andExpect(jsonPath("$.work.treasureId").isEmpty());
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(status().isOk());
        send(delete(ROOT + "/{id}", work), token, null).andExpect(status().isNoContent());
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(status().isOk());
    }
    @Test void stagesPublicationAndTreasureAreIndependent() throws Exception {
        String token = register(); long work = create(token, "完成作品");
        var content = Map.of("title", "原有奇珍", "description", "保留策展說明", "acquiredOn", LocalDate.now(clock).toString());
        long treasure = json(send(post("/api/treasures"), token, content)).get("id").asLong();
        send(put(ROOT + "/{id}/treasure", work), token, Map.of("treasureId", treasure)).andExpect(jsonPath("$.work.treasureId").value(treasure));
        send(put(ROOT + "/{id}/stage", work), token, Map.of("stage", "SHAREABLE", "firstCompletedOn", LocalDate.now(clock).toString())).andExpect(status().isOk());
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(jsonPath("$.description").value("保留策展說明"));
        send(put(ROOT + "/{id}/stage", work), token, Map.of("stage", "REVISING")).andExpect(jsonPath("$.work.treasureId").value(treasure));
        send(put(ROOT + "/{id}/share", work), token, Map.of("published", false, "shareUrl", "https://example.com/private")).andExpect(jsonPath("$.work.published").value(false));
        send(get(ROOT).param("stage", "REVISING").param("published", "false"), token, null).andExpect(jsonPath("$.totalElements").value(1));
        em.flush(); em.clear();
        send(delete("/api/treasures/{id}", treasure), token, null).andExpect(status().isNoContent());
        em.flush(); em.clear();
        send(get(ROOT + "/{id}", work), token, null).andExpect(jsonPath("$.work.treasureId").isEmpty());
    }
    @Test void treasureCanCollectMultipleActiveWorksAndRejectArchivedOrForeignWorks() throws Exception {
        String token = register(), other = register();
        long first = create(token, "First work"), second = create(token, "Second work"), foreign = create(other, "Foreign work");
        long treasure = json(send(post("/api/treasures"), token, Map.of("title", "Collection", "acquiredOn", LocalDate.now(clock).toString()))).get("id").asLong();
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, second), "expectedWorkIds", List.of()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        send(get(ROOT + "/treasure/{id}", treasure), token, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        send(put(ROOT + "/{id}/archive", second), token, null).andExpect(status().isOk());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, second), "expectedWorkIds", List.of(first, second))).andExpect(status().isOk());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, foreign), "expectedWorkIds", List.of(first, second))).andExpect(status().isNotFound());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first), "expectedWorkIds", List.of(first, second))).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }
    @Test void treasureEditSavesWorksAtomicallyAndPreservesArchivedRelations() throws Exception {
        String token = register(), other = register();
        long first = create(token, "First"), second = create(token, "Second"), foreign = create(other, "Foreign");
        var created = json(send(post("/api/treasures"), token, Map.of("title", "Original", "acquiredOn", LocalDate.now(clock).toString())).andExpect(status().isOk()));
        long treasure = created.get("id").asLong();
        send(put("/api/treasures/{id}", treasure), token, Map.of("title", "Updated", "acquiredOn", LocalDate.now(clock).toString())).andExpect(status().isOk());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, second), "expectedWorkIds", List.of())).andExpect(status().isOk());
        send(put(ROOT + "/{id}/archive", second), token, null).andExpect(status().isOk());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, foreign), "expectedWorkIds", List.of(first, second))).andExpect(status().isNotFound());
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(jsonPath("$.title").value("Updated"));
        send(get(ROOT + "/treasure/{id}", treasure), token, null).andExpect(jsonPath("$.length()").value(2));
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first, second), "expectedWorkIds", List.of(first, second))).andExpect(status().isOk());
        send(put(ROOT + "/treasure/{id}/works", treasure), token, Map.of("workIds", List.of(first), "expectedWorkIds", List.of())).andExpect(status().isConflict());
        send(get(ROOT + "/treasure/{id}", treasure), token, null).andExpect(jsonPath("$.length()").value(2));
    }
    @Test void demoWorkCanBeEditedResetAndExpiredWithAllDependencies() throws Exception {
        var session = json(send(post("/api/auth/demo-sessions"), null, Map.of("library", "writing")).andExpect(status().isOk()));
        String token = session.get("token").asText(); long owner = session.get("id").asLong();
        var result = json(send(get(ROOT), token, null)); long work = result.get("content").get(0).get("id").asLong();
        send(put(ROOT + "/{id}/body", work), token, Map.of("body", "示範續寫", "expectedVersion", 0)).andExpect(status().isOk());
        var userBeforeReset = users.findById(owner).orElseThrow();
        var card = cards.saveAndFlush(Card.builder().user(userBeforeReset).type("note").title("隔離 Demo 素材").build());
        send(post(ROOT + "/{id}/sources", work), token, Map.of("expectedVersion", 1, "sources", List.of(Map.of("kind", "LINK", "material", Map.of("url", "https://example.com/card/" + card.getId()))))).andExpect(status().isOk());
        send(put(ROOT + "/{id}/stage", work), token, Map.of("stage", "SHAREABLE")).andExpect(status().isOk());
        send(post(ROOT + "/{id}/treasure", work), token, Map.of("title", "Demo 入藏", "acquiredOn", LocalDate.now(clock).toString())).andExpect(status().isOk());
        send(post("/api/auth/demo-sessions/reset"), token, null).andExpect(status().isOk());
        // 模擬重設請求完成後的持久化邊界，避免測試外層交易保留已批次刪除的舊實體。
        em.flush(); em.clear();
        assertThat(works.existsById(work)).isFalse();
        assertThat(sources.findByWorkIdOrderByIdDesc(work)).isEmpty();
        send(get(ROOT), token, null).andExpect(jsonPath("$.totalElements").value(1));
        var user = users.findById(owner).orElseThrow(); user.setDemoExpiresAt(ZonedDateTime.now(clock).minusMinutes(1)); users.saveAndFlush(user);
        demo.clearExpiredSessions(); em.flush(); em.clear();
        assertThat(users.existsById(owner)).isFalse();
    }
    private String register() throws Exception {
        String suffix = UUID.randomUUID().toString();
        return json(send(post("/api/auth/register"), null, Map.of("username", "work-" + suffix.substring(0, 8), "email", suffix + "@example.com", "password", "password123")).andExpect(status().isOk())).get("token").asText();
    }
    private long create(String token, String title) throws Exception { return json(send(post(ROOT), token, Map.of("title", title, "editorMode", "INTERNAL")).andExpect(status().isOk())).get("work").get("id").asLong(); }
    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        if (token != null) req.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        return mvc.perform(req);
    }
    private JsonNode json(ResultActions result) throws Exception { return mapper.readTree(result.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)); }
}
