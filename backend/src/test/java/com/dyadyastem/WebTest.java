package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.dyadyastem.security.TokenService;

import tools.jackson.databind.json.JsonMapper;

@AutoConfigureMockMvc
class WebTest extends PostgresTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TokenService tokens;

    @Autowired
    JsonMapper json;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiIsServed() throws Exception {
        mvc.perform(get("/openapi.json")).andExpect(status().isOk());
    }

    @Test
    void openApiDocumentsTheHealthRouteAndAuthThrottling() throws Exception {
        String spec = mvc.perform(get("/openapi.json")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        var tree = json.readTree(spec);
        var paths = tree.path("paths");
        for (String route : List.of("/auth/email/check", "/auth/register", "/auth/login", "/auth/logout")) {
            assertThat(paths.path(route).path("post").path("responses").path("429").path("$ref").asString())
                    .isEqualTo("#/components/responses/AuthRateLimited");
        }
        assertThat(paths.path("/auth/me").path("get").path("responses").has("429")).isTrue();
        assertThat(paths.path("/health").path("get").path("responses").has("200")).isTrue();
        assertThat(paths.path("/projects/{id}/state").path("patch").path("responses").has("422")).isTrue();
        assertThat(paths.path("/projects").path("post").path("responses").has("202")).isTrue();
        var state = tree.path("components").path("schemas").path("StatePatchRequest");
        assertThat(state.path("required").get(0).asString()).isEqualTo("active_fragment_id");
        assertThat(state.path("properties").path("active_fragment_id").path("anyOf").get(1).path("type").asString())
                .isEqualTo("null");
        var limited = tree.path("components").path("responses").path("AuthRateLimited");
        assertThat(limited.path("headers").has("Retry-After")).isTrue();
        assertThat(limited.path("content").path("application/json").path("example").path("detail").asString())
                .isEqualTo("rate_limited");
    }

    @Test
    void swaggerUiIsServedOnDocs() throws Exception {
        mvc.perform(get("/docs")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void wrongMethodReturnsDetail() throws Exception {
        // 405 тоже должен приходить в едином формате { "detail": ... }, а не в стандартном формате Spring
        mvc.perform(post("/health"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.detail").value("method_not_allowed"));
    }

    @Test
    void unknownPathReturnsDetail() throws Exception {
        // без токена любой закрытый адрес — 401, существует он или нет; с токеном — 404 в формате detail
        mvc.perform(get("/nope")).andExpect(status().isUnauthorized());
        String token = tokens.issue(UUID.randomUUID());
        mvc.perform(get("/nope").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
    }

    @Test
    void corsAllowsFrontend() throws Exception {
        mvc.perform(options("/health")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
