package com.echogallery.demo;

import java.time.Clock;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import com.echogallery.user.UserRepository;
import com.echogallery.card.CardRepository;
import com.echogallery.thinking.ThinkingIssueRepository;
import com.echogallery.work.WorkSourceRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DemoSessionIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Autowired DemoSessionService demos;
    @Autowired UserRepository users;
    @Autowired CardRepository cards;
    @Autowired ThinkingIssueRepository issues;
    @Autowired WorkSourceRepository sources;
    @Autowired Clock clock;

    @Test void everyLibrarySeedsReadableThinkingAndWorkRelationsThenResetAndExpiryCleanOnlyOwner() throws Exception {
        for (String library : new String[] {"tech", "writing"}) {
            var session = read(send(post("/api/auth/demo-sessions"), null, Map.of("library", library)).andExpect(status().isOk()));
            String token = session.get("token").asText(); long owner = session.get("id").asLong();
            String other = register(); long privateIssue = issue(other, "另一帳號保留的議題");
            var list = read(send(get("/api/thinking/issues"), token, null).andExpect(status().isOk()));
            assertThat(list.get("totalElements").asLong()).isEqualTo(2);
            long initialId = list.get("content").get(0).get("id").asLong();
            send(get("/api/thinking/issues/{id}/content", initialId), token, null).andExpect(status().isOk());
            long unclassified = issue(token, "沒有領域也必須清掉");
            send(post("/api/thinking/issues/{id}/records", unclassified), token,
                    Map.of("text", "本次測試", "requestId", UUID.randomUUID(), "expectedContentVersion", 0)).andExpect(status().isOk());
            send(post("/api/thinking/issues/{id}/materials", unclassified), token,
                    Map.of("material", Map.of("url", "https://example.com/demo"), "expectedMaterialsVersion", 0)).andExpect(status().isOk());
            long work = read(send(get("/api/creative-works"), token, null)).get("content").get(0).get("id").asLong();
            send(get("/api/creative-works/{id}/sources", work), token, null).andExpect(jsonPath("$.items[0].kind").value("ISSUE"));
            send(post("/api/auth/demo-sessions/reset"), token, null).andExpect(status().isOk());
            em.flush(); em.clear();
            assertThat(issues.existsById(initialId)).isFalse();
            assertThat(issues.existsById(unclassified)).isFalse();
            assertThat(sources.findByWorkIdOrderByIdDesc(work)).isEmpty();
            assertThat(issues.existsById(privateIssue)).isTrue();
            assertThat(cards.findAllByUserId(owner)).hasSize(15);
            var user = users.findById(owner).orElseThrow();
            user.setDemoExpiresAt(ZonedDateTime.now(clock).minusMinutes(1)); users.saveAndFlush(user);
            demos.clearExpiredSessions(); em.flush(); em.clear();
            assertThat(users.existsById(owner)).isFalse();
            assertThat(issues.findByUserId(owner)).isEmpty();
            assertThat(cards.findAllByUserId(owner)).isEmpty();
            assertThat(issues.existsById(privateIssue)).isTrue();
        }
    }
}
