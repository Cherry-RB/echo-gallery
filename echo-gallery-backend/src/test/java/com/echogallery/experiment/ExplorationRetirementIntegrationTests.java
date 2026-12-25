package com.echogallery.experiment;

import org.junit.jupiter.api.Test;
import com.echogallery.support.AuthenticatedIntegrationTestBase;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class ExplorationRetirementIntegrationTests extends AuthenticatedIntegrationTestBase {
    @Test void legacyEndpointsReturnGoneWithoutReadingRetiredTables() throws Exception {
        String token = register();
        for (String path : new String[] {"/api/experiments", "/api/experiments/999/records", "/api/experiment-tasks",
                "/api/experiment-templates", "/api/nourishment-feelings", "/api/cards/999/exploration-threads"}) {
            send(get(path), token, null).andExpect(status().isGone());
        }
        send(post("/api/experiments"), token, java.util.Map.of("title", "舊畫面")).andExpect(status().isGone());
    }
}
