package com.echogallery.cardtheme;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.echogallery.card.CardRepository;
import com.echogallery.support.IntegrationTestBase;
import com.echogallery.tag.TagRepository;
import com.echogallery.user.UserRepository;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@AutoConfigureMockMvc
class CardThemeBoardIntegrationTests extends IntegrationTestBase {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired CardThemeBoardRepository themeBoards;
    @Autowired CardRepository cards;
    @Autowired TagRepository tags;
    @Autowired UserRepository users;

    @BeforeEach
    @AfterEach
    void cleanDatabase() {
        themeBoards.deleteAll();
        cards.deleteAll();
        tags.deleteAll();
        users.deleteAll();
    }

    @Test
    void filtersActiveCardsByThemeTagsAndRespectsAndOrModes() throws Exception {
        String token = register("theme-owner", "theme-owner@example.com");
        long artOnly = createCard(token, "art only", List.of("art"));
        long writingOnly = createCard(token, "writing only", List.of("writing"));
        long both = createCard(token, "both", List.of("art", "writing"));
        long archived = createCard(token, "archived", List.of("art"));
        archive(token, archived);

        long artId = tagId(artOnly, "art");
        long writingId = tagId(writingOnly, "writing");
        long orThemeId = createTheme(token, "inspiration", List.of(artId, writingId), "OR");
        long andThemeId = createTheme(token, "both tags", List.of(artId, writingId), "AND");

        assertThat(listCardIds(token, orThemeId)).containsExactlyInAnyOrder(artOnly, writingOnly, both);
        assertThat(listCardIds(token, andThemeId)).containsExactly(both);
    }

    @Test
    void supportsAllCardLibraryViewsWithinThemeScope() throws Exception {
        String token = register("theme-views-owner", "theme-views-owner@example.com");
        long recent = createCard(token, "recent art", List.of("art"));
        long hot = createCard(token, "hot art", List.of("art"));
        long archived = createCard(token, "archived art", List.of("art"));
        long snoozed = createCard(token, "snoozed art", List.of("art"));
        long outsideTheme = createCard(token, "writing only", List.of("writing"));
        long themeId = createTheme(token, "art theme", List.of(tagId(recent, "art")), "OR");

        var hotCard = cards.findById(hot).orElseThrow();
        hotCard.setLikeCount(5);
        var snoozedCard = cards.findById(snoozed).orElseThrow();
        snoozedCard.setSnoozeCount(11);
        cards.saveAll(List.of(hotCard, snoozedCard));
        archive(token, archived);

        assertThat(listCardIds(token, themeId, "all", 0))
                .containsExactlyInAnyOrder(recent, hot, snoozed)
                .doesNotContain(archived, outsideTheme);
        assertThat(listCardIds(token, themeId, "hot", 0))
                .containsExactlyInAnyOrder(recent, hot, snoozed)
                .doesNotContain(archived, outsideTheme);
        assertThat(listCardIds(token, themeId, "archived", 0))
                .containsExactly(archived);
        assertThat(listCardIds(token, themeId, "snoozed", 10))
                .containsExactly(snoozed);

        MvcResult random = mockMvc.perform(post("/api/cards/random")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pageSize\":20,\"seed\":\"00000000-0000-0000-0000-000000000001\",\"themeBoardId\":%d}".formatted(themeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isNotEmpty())
                .andReturn();
        JsonNode randomContent = objectMapper.readTree(random.getResponse().getContentAsString()).get("content");
        List<Long> randomIds = java.util.stream.StreamSupport.stream(randomContent.spliterator(), false)
                .map(node -> node.get("id").asLong())
                .toList();
        assertThat(randomIds).allMatch(id -> List.of(recent, hot, snoozed).contains(id));
        assertThat(randomIds).doesNotContain(archived, outsideTheme);
    }

    @Test
    void preservesOwnerBoundaryAndUnlinksDeletedTagsWithoutDeletingTheme() throws Exception {
        String ownerToken = register("theme-owner-two", "theme-owner-two@example.com");
        String otherToken = register("theme-other", "theme-other@example.com");
        long cardId = createCard(ownerToken, "owner card", List.of("art"));
        long tagId = tagId(cardId, "art");
        long themeId = createTheme(ownerToken, "owner theme", List.of(tagId), "OR");

        mockMvc.perform(post("/api/cards/list")
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardType\":\"all\",\"themeBoardId\":%d}".formatted(themeId)))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/tags/{id}", tagId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isNoContent());

        mockMvc.perform(post("/api/cards/list")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardType\":\"all\",\"themeBoardId\":%d}".formatted(themeId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/card-theme-boards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(ownerToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(themeId))
                .andExpect(jsonPath("$[0].tags").isEmpty());
    }

    @Test
    void supportsDefaultReplacementReorderAndDeletion() throws Exception {
        String token = register("theme-order-owner", "theme-order-owner@example.com");
        long firstCard = createCard(token, "first", List.of("first"));
        long secondCard = createCard(token, "second", List.of("second"));
        long firstId = createTheme(token, "first theme", List.of(tagId(firstCard, "first")), "OR");
        long secondId = createTheme(token, "second theme", List.of(tagId(secondCard, "second")), "OR");

        mockMvc.perform(put("/api/card-theme-boards/{id}/default", firstId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));
        mockMvc.perform(put("/api/card-theme-boards/{id}/default", secondId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));

        mockMvc.perform(put("/api/card-theme-boards/order")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"themeBoardIds\":[%d,%d,%d]}".formatted(firstId, secondId, firstId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/card-theme-boards/order")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"themeBoardIds\":[%d,%d]}".formatted(secondId, firstId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[0].isDefault").value(true))
                .andExpect(jsonPath("$[1].id").value(firstId))
                .andExpect(jsonPath("$[1].isDefault").value(false));

        mockMvc.perform(delete("/api/card-theme-boards/{id}", secondId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
        assertThat(themeBoards.findById(secondId)).isEmpty();
        assertThat(themeBoards.findById(firstId)).isPresent();
    }

    private List<Long> listCardIds(String token, long themeId) throws Exception {
        return listCardIds(token, themeId, "all", 0);
    }

    private List<Long> listCardIds(String token, long themeId, String boardType, int threshold) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/cards/list")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"boardType\":\"%s\",\"threshold\":%d,\"themeBoardId\":%d}"
                                .formatted(boardType, threshold, themeId)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode nodes = objectMapper.readTree(result.getResponse().getContentAsString());
        return java.util.stream.StreamSupport.stream(nodes.spliterator(), false)
                .map(node -> node.get("id").asLong())
                .toList();
    }

    private long createTheme(String token, String name, List<Long> tagIds, String tagMode) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/card-theme-boards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ThemeRequest(name, tagIds, tagMode))))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long createCard(String token, String title, List<String> tagNames) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/cards")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new CardRequest("note", title, tagNames, 10))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private long tagId(long cardId, String name) {
        Long userId = cards.findById(cardId).orElseThrow().getUser().getId();
        return tags.findByUserIdAndName(userId, name).orElseThrow().getId();
    }

    private void archive(String token, long cardId) throws Exception {
        mockMvc.perform(put("/api/cards/{id}/archive", cardId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"archivedStatus\":true}"))
                .andExpect(status().isOk());
    }

    private String register(String username, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new RegistrationRequest(username, email, "password123"))))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }

    private record RegistrationRequest(String username, String email, String password) {
    }

    private record CardRequest(String type, String title, List<String> tags, Integer intervalDays) {
    }

    private record ThemeRequest(String name, List<Long> tagIds, String tagMode) {
    }
}
