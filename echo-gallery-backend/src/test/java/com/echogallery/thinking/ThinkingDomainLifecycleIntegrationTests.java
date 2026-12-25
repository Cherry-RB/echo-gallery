package com.echogallery.thinking;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ThinkingDomainLifecycleIntegrationTests extends AuthenticatedIntegrationTestBase {
    private static final String DOMAINS = "/api/thinking/domains";
    private static final String ISSUES = "/api/thinking/issues";

    @Test void archiveRestoreAndDeletePreserveIssueContentsMaterialsAndWorkLinks() throws Exception {
        String token = register(), stranger = register();
        long domain = domain(token), archivedIssue = issue(token, "閱讀的思考"), unclassified = issue(token, "未分類");
        send(patch(ISSUES + "/{id}/info", archivedIssue), token,
                Map.of("domainId", domain, "expectedInfoVersion", 0)).andExpect(status().isOk());
        send(post(ISSUES + "/{id}/materials", archivedIssue), token, Map.of("material", Map.of("url", "https://example.com/read"),
                "expectedMaterialsVersion", 0)).andExpect(status().isOk());
        long work = read(send(post("/api/creative-works"), token, Map.of("title", "閱讀筆記", "editorMode", "INTERNAL",
                "domainId", domain, "sources", List.of(Map.of("kind", "ISSUE", "issueId", archivedIssue))))
                .andExpect(status().isOk())).get("work").get("id").asLong();
        send(put(DOMAINS + "/{id}/archive", domain), stranger, Map.of("archived", true, "expectedVersion", 0))
                .andExpect(status().isNotFound());
        send(put(DOMAINS + "/{id}/archive", domain), token, Map.of("archived", true, "expectedVersion", 0))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(true));
        send(put(DOMAINS + "/{id}/archive", domain), token, Map.of("archived", false, "expectedVersion", 0))
                .andExpect(status().isConflict());
        send(get(ISSUES), token, null).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(unclassified));
        send(get(ISSUES).param("archivedDomains", "true"), token, null).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(archivedIssue));
        send(get(ISSUES).param("archivedDomains", "true").param("domainId", String.valueOf(domain)), token, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        send(get(ISSUES).param("archivedDomains", "true").param("unclassified", "true"), token, null)
                .andExpect(status().isBadRequest());
        send(get(ISSUES + "/{id}", archivedIssue), token, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.domain.id").value(domain)).andExpect(jsonPath("$.status").value("INCUBATING"));
        send(post(ISSUES + "/{id}/records", archivedIssue), token, Map.of("text", "封存領域後仍可補充", "requestId", UUID.randomUUID(),
                "expectedContentVersion", 0)).andExpect(status().isOk());
        send(post(ISSUES), token, Map.of("title", "不新增至封存領域", "domainId", domain, "requestId", UUID.randomUUID()))
                .andExpect(status().isConflict());
        send(patch(ISSUES + "/{id}/info", unclassified), token, Map.of("domainId", domain, "expectedInfoVersion", 0))
                .andExpect(status().isConflict());
        send(patch(ISSUES + "/{id}/info", archivedIssue), token, Map.of("domainId", domain, "title", "原歸屬可保留", "expectedInfoVersion", 1))
                .andExpect(status().isOk());
        send(get("/api/creative-works/domains"), token, null).andExpect(jsonPath("$[0].archived").value(true));
        send(post("/api/creative-works"), token, Map.of("title", "不可新選封存領域", "editorMode", "INTERNAL", "domainId", domain))
                .andExpect(status().isConflict());
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.items[0].issueId").value(archivedIssue));
        send(put(DOMAINS + "/{id}/archive", domain), token, Map.of("archived", false, "expectedVersion", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.archived").value(false));
        send(get(ISSUES), token, null).andExpect(jsonPath("$.totalElements").value(2));
        send(get(ISSUES).param("archivedDomains", "true"), token, null).andExpect(jsonPath("$.totalElements").value(0));
        send(delete(DOMAINS + "/{id}", domain).param("expectedVersion", "2"), token, null).andExpect(status().isOk());
        send(get(ISSUES + "/{id}/materials", archivedIssue), token, null).andExpect(jsonPath("$.items.length()").value(1));
        send(get(ISSUES + "/{id}/content", archivedIssue), token, null).andExpect(jsonPath("$.latestText").value("封存領域後仍可補充"));
        send(get("/api/creative-works/{id}", work), token, null).andExpect(jsonPath("$.work.domainId").isEmpty());
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test void orderingPersistsAcrossDomainSelectorsAndRejectsStaleIncompleteDuplicateAndForeignIds() throws Exception {
        String token = register(), stranger = register();
        long first = domain(token);
        long second = read(send(post(DOMAINS), token, Map.of("name", "第二個領域"))).get("id").asLong();
        long foreign = domain(stranger);
        send(put(DOMAINS + "/order"), token, Map.of("domains", List.of(position(first, 0))))
                .andExpect(status().isConflict());
        send(put(DOMAINS + "/order"), token, Map.of("domains", List.of(position(first, 0), position(first, 0))))
                .andExpect(status().isConflict());
        send(put(DOMAINS + "/order"), token, Map.of("domains", List.of(position(first, 0), position(foreign, 0))))
                .andExpect(status().isConflict());
        send(put(DOMAINS + "/order"), token, Map.of("domains", List.of(position(second, 0), position(first, 0))))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(second));
        send(get(DOMAINS), token, null).andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[1].id").value(first));
        send(get("/api/creative-works/domains"), token, null).andExpect(jsonPath("$[0].id").value(second));
        send(put(DOMAINS + "/order"), token, Map.of("domains", List.of(position(first, 0), position(second, 0))))
                .andExpect(status().isConflict());
        send(get(DOMAINS), token, null).andExpect(jsonPath("$[0].id").value(second));
        long third = read(send(post(DOMAINS), token, Map.of("name", "最後新增"))).get("id").asLong();
        send(get(DOMAINS), token, null).andExpect(jsonPath("$[2].id").value(third));
    }

    private Map<String, Object> position(long id, long version) { return Map.of("id", id, "expectedVersion", version); }
}
