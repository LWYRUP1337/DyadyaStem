package com.dyadyastem;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.dyadyastem.security.TokenService;

@AutoConfigureMockMvc
class WebTest extends PostgresTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    TokenService tokens;

    @Test
    void healthIsUp() throws Exception {
        mvc.perform(get("/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void openApiIsServed() throws Exception {
        mvc.perform(get("/openapi.json")).andExpect(status().isOk());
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
