package com.echogallery.support;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@Transactional
public abstract class AuthenticatedIntegrationTestBase extends IntegrationTestBase {
    @Autowired protected MockMvc mvc;
    @Autowired protected ObjectMapper mapper;
    @Autowired protected jakarta.persistence.EntityManager em;

    protected String register() throws Exception {
        String suffix = UUID.randomUUID().toString();
        return read(send(post("/api/auth/register"), null, Map.of("username", "thinking-" + suffix.substring(0, 8),
                "email", suffix + "@example.com", "password", "password123")).andExpect(status().isOk())).get("token").asText();
    }

    protected ResultActions send(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        if (token != null) request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body));
        return mvc.perform(request);
    }

    protected JsonNode read(ResultActions result) throws Exception {
        return mapper.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected long issue(String token, String title) throws Exception {
        return read(send(post("/api/thinking/issues"), token,
                Map.of("title", title, "requestId", UUID.randomUUID())).andExpect(status().isOk())).get("id").asLong();
    }

    protected long domain(String token) throws Exception {
        return read(send(post("/api/thinking/domains"), token,
                Map.of("name", "生活", "description", "保留的說明", "desiredChange", "更自在"))).get("id").asLong();
    }
}
