package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.dyadyastem.security.TokenService;

import jakarta.servlet.MultipartConfigElement;

@AutoConfigureMockMvc
class ApiValidationTest extends PostgresTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    TokenService tokens;

    @Autowired
    MultipartConfigElement multipart;

    @Test
    void malformedJsonUsesTheApiErrorEnvelope() throws Exception {
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().json("{\"detail\":\"validation_error\"}", org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void wrongContentTypeUsesJsonAndPreservesSupportedTypes() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.TEXT_PLAIN).content("invalid"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string(HttpHeaders.ACCEPT, org.hamcrest.Matchers.containsString(MediaType.APPLICATION_JSON_VALUE)))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().json("{\"detail\":\"unsupported_media_type\"}"));
    }

    @Test
    void wrongMethodPreservesAllowHeader() throws Exception {
        mvc.perform(post("/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(UUID.randomUUID())))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, org.hamcrest.Matchers.containsString("GET")))
                .andExpect(content().json("{\"detail\":\"method_not_allowed\"}"));
    }

    @Test
    void invalidProjectIdUsesSnakeCaseFieldDetail() throws Exception {
        mvc.perform(get("/projects/{id}/fragments/{fragment_id}", UUID.randomUUID(), "bad")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.issue(UUID.randomUUID())))
                .andExpect(status().isUnprocessableContent())
                .andExpect(content().json("{\"detail\":\"fragment_id: invalid_value\"}"));
    }

    @Test
    void multipartAllowsFormOverheadAboveTheFileLimit() {
        assertThat(multipart.getMaxFileSize()).isEqualTo(25L * 1024 * 1024);
        assertThat(multipart.getMaxRequestSize()).isGreaterThan(multipart.getMaxFileSize());
    }
}
