package com.echogallery.material;

import java.time.LocalDate;
import java.util.Map;
import java.util.List;
import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MaterialSeparationIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Test void internationalizedUrlsRoundTripAcrossEveryRemainingMaterialParent() throws Exception {
        String token = register();
        String url = "https://例子.測試:8443/文章?from=all&theme=中文&theme=all&encoded=%2F+a#段落";
        var material = Map.of("url", url, "label", "中文來源", "note", "原樣保留");
        long id = issue(token, "中文素材");
        send(post("/api/thinking/issues/{id}/materials", id), token,
                Map.of("material", material, "expectedMaterialsVersion", 0)).andExpect(status().isOk());
        long work = read(send(post("/api/creative-works"), token, Map.of("title", "作品", "editorMode", "INTERNAL",
                "sources", List.of(Map.of("kind", "LINK", "material", material)))).andExpect(status().isOk()))
                .get("work").get("id").asLong();
        long treasure = read(send(post("/api/treasures"), token, Map.of("title", "展品", "acquiredOn", LocalDate.now().toString(),
                "materials", List.of(material))).andExpect(status().isOk())).get("id").asLong();
        send(post("/api/treasures/{id}/yields", treasure), token,
                Map.of("title", "再次運用", "occurredOn", LocalDate.now().toString(), "material", material)).andExpect(status().isOk());
        em.flush(); em.clear();
        send(get("/api/thinking/issues/{id}/materials", id), token, null).andExpect(jsonPath("$.items[0].url").value(url));
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.items[0].material.url").value(url));
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(jsonPath("$.materials[0].url").value(url));
        send(get("/api/treasures/{id}/yields", treasure), token, null).andExpect(jsonPath("$.content[0].material.url").value(url));
    }

    @Test void materialEditsKeepIdentityAndDoNotChangeIssueTextOrOtherVersionPartitions() throws Exception {
        String token = register(); long id = issue(token, "原本的議題");
        long material = read(send(post("/api/thinking/issues/{id}/materials", id), token,
                Map.of("material", Map.of("url", "https://example.com/original"), "expectedMaterialsVersion", 0))
                .andExpect(status().isOk())).get("items").get(0).get("id").asLong();
        send(put("/api/thinking/issues/{id}/materials/{mid}", id, material), token,
                Map.of("material", Map.of("url", "https://example.com/revised", "note", "新備註"), "expectedMaterialsVersion", 1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.items[0].id").value(material));
        send(get("/api/thinking/issues/{id}", id), token, null).andExpect(jsonPath("$.title").value("原本的議題"))
                .andExpect(jsonPath("$.infoVersion").value(0)).andExpect(jsonPath("$.contentVersion").value(0))
                .andExpect(jsonPath("$.counterVersion").value(0));
    }

    @Test void retiredFieldsFailExplicitlyAndOldEndpointsStillRequireAuthentication() throws Exception {
        String token = register();
        send(post("/api/creative-works"), token, Map.of("title", "舊客戶端", "editorMode", "INTERNAL", "experimentId", 123))
                .andExpect(status().isBadRequest());
        send(post("/api/treasures"), token, Map.of("title", "舊展品", "acquiredOn", LocalDate.now().toString(), "sourceExperimentId", 123))
                .andExpect(status().isBadRequest());
        send(get("/api/experiments"), null, null).andExpect(status().isUnauthorized());
        send(get("/api/experiments"), token, null).andExpect(status().isGone());
    }

    @Test void issueCandidatesPaginateAfterOwnerAndLiteralSearchFiltersWithoutRequiringADomain() throws Exception {
        String token = register(); long matched = issue(token, "100%_ literal");
        issue(token, "100XX wildcard"); issue(register(), "100%_ foreign");
        send(get("/api/creative-works/candidates").param("kind", "ISSUE").param("keyword", "%_").param("size", "1"), token, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].issueId").value(matched));
        send(get("/api/creative-works/candidates").param("kind", "ISSUE").param("size", "1"), token, null)
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.content.length()").value(1));
        send(get("/api/creative-works/candidates").param("kind", "RECORD"), token, null).andExpect(status().isGone());
    }

    @Test void collectionDeletionDoesNotAlterIndependentIssueWorkAndTreasureMaterials() throws Exception {
        String token = register();
        long card = read(send(post("/api/cards"), token, Map.of("type", "note", "title", "之後刪除"))).get("id").asLong();
        String url = "https://echo-gallery-frontend.onrender.com/card/" + card + "?from=all&theme=all";
        long issue = issue(token, "素材網址不等於資料關聯");
        send(post("/api/thinking/issues/{id}/materials", issue), token,
                Map.of("material", Map.of("url", url, "note", "獨立備註"), "expectedMaterialsVersion", 0)).andExpect(status().isOk());
        long work = read(send(post("/api/creative-works"), token, Map.of("title", "作品", "editorMode", "INTERNAL",
                "sources", List.of(Map.of("kind", "LINK", "material", Map.of("url", url)), Map.of("kind", "ISSUE", "issueId", issue))))
                .andExpect(status().isOk())).get("work").get("id").asLong();
        long treasure = read(send(post("/api/treasures"), token, Map.of("title", "展品", "acquiredOn", LocalDate.now().toString(),
                "materials", List.of(Map.of("url", url))))).get("id").asLong();
        send(delete("/api/cards/{id}", card), token, null).andExpect(status().isOk());
        send(get("/api/thinking/issues/{id}/materials", issue), token, null).andExpect(jsonPath("$.items[0].url").value(url));
        send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.items.length()").value(2));
        send(get("/api/treasures/{id}", treasure), token, null).andExpect(jsonPath("$.materials[0].url").value(url))
                .andExpect(jsonPath("$.sourceExperiment").doesNotExist());
        send(post("/api/thinking/issues/{id}/materials", issue), token,
                Map.of("material", Map.of("url", "/card/123"), "expectedMaterialsVersion", 1)).andExpect(status().isBadRequest());
        send(get("/api/thinking/issues/{id}/materials", issue), register(), null).andExpect(status().isNotFound());
    }
}
