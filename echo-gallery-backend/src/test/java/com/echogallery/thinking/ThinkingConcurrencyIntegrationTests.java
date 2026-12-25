package com.echogallery.thinking;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import com.echogallery.user.UserRepository;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ThinkingConcurrencyIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Autowired ThinkingService thinking;
    @Autowired ThinkingIssueRepository issues;
    @Autowired UserRepository users;
    @Autowired TransactionTemplate transactions;

    @Test void simultaneousTabsNeverLoseAnAppendAndIdenticalRetriesCountOnlyOnce() throws Exception {
        String token = register(); long id = issue(token, "兩個分頁");
        long owner = issues.findById(id).orElseThrow().getUser().getId();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            var one = Map.of("text", "第一個分頁", "requestId", UUID.randomUUID(), "expectedContentVersion", 0);
            var two = Map.of("text", "第二個分頁", "requestId", UUID.randomUUID(), "expectedContentVersion", 0);
            var results = List.of(executor.submit(() -> append(token,id,one,start)), executor.submit(() -> append(token,id,two,start)));
            start.countDown();
            assertThat(List.of(results.get(0).get(20,TimeUnit.SECONDS), results.get(1).get(20,TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(200,409);
            var retry = Map.of("text", "同一個請求", "requestId", UUID.randomUUID(), "expectedContentVersion", 1);
            var retryStart = new CountDownLatch(1);
            var retries = List.of(executor.submit(() -> append(token,id,retry,retryStart)), executor.submit(() -> append(token,id,retry,retryStart)));
            retryStart.countDown();
            assertThat(List.of(retries.get(0).get(20,TimeUnit.SECONDS),retries.get(1).get(20,TimeUnit.SECONDS))).containsOnly(200);
            assertThat(read(send(get("/api/thinking/issues/{id}",id),token,null)).get("recordCount").asLong()).isEqualTo(2);
        } finally {
            transactions.executeWithoutResult(status -> { thinking.clearOwner(owner); users.deleteById(owner); users.flush(); });
        }
    }

    private int append(String token, long id, Object body, CountDownLatch start) throws Exception {
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("測試同步逾時");
        return send(post("/api/thinking/issues/{id}/records",id),token,body).andReturn().getResponse().getStatus();
    }
}
