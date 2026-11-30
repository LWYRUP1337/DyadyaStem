package com.dyadyastem;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@AutoConfigureMockMvc
@TestPropertySource(properties = "app.auth-rate-limit.max-requests=2")
class AuthRateLimitTest extends PostgresTest {

    @Autowired
    MockMvc mvc;

    @Test
    void limitsAllAuthRoutesPerClientAndPreservesCors() throws Exception {
        String client = "192.0.2.1";
        String origin = "http://localhost:5173";

        mvc.perform(from(options("/auth/login")
                .header(HttpHeaders.ORIGIN, origin)
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"), client))
                .andExpect(status().isOk());
        mvc.perform(from(emailCheck(), client)).andExpect(status().isOk());
        mvc.perform(from(get("/auth/me"), client)).andExpect(status().isUnauthorized());
        mvc.perform(from(post("/auth/login").header(HttpHeaders.ORIGIN, origin)
                .header("X-Forwarded-For", "192.0.2.99"), client))
                .andExpect(status().isTooManyRequests())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.RETRY_AFTER, org.hamcrest.Matchers.matchesPattern("[1-9][0-9]*")))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin))
                .andExpect(jsonPath("$.detail").value("rate_limited"));

        mvc.perform(from(emailCheck(), "192.0.2.2")).andExpect(status().isOk());
        mvc.perform(from(get("/health"), client)).andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder emailCheck() {
        return post("/auth/email/check").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"limit-test@example.com\"}");
    }

    private static MockHttpServletRequestBuilder from(MockHttpServletRequestBuilder request, String address) {
        request.with(http -> {
            http.setRemoteAddr(address);
            return http;
        });
        return request;
    }
}
