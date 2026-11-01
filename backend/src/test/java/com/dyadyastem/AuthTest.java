package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.dyadyastem.repository.UserRepository;

import tools.jackson.databind.json.JsonMapper;

@AutoConfigureMockMvc
class AuthTest extends PostgresTest {

    static final String PASSWORD = "secret123";

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    UserRepository users;

    @Test
    void registerReturnsTokenThatOpensMe() throws Exception {
        String email = uniqueEmail();
        String body = register(email, PASSWORD, PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.id").isString())
                .andReturn().getResponse().getContentAsString();
        String token = json.readTree(body).get("access_token").asString();

        mvc.perform(get("/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
        // пароль хранится только хэшем (НФТ-4)
        assertThat(users.findByEmail(email).orElseThrow().getPasswordHash()).startsWith("$2").doesNotContain(PASSWORD);
    }

    @Test
    void emailIsStoredLowercaseAndTrimmed() throws Exception {
        String email = uniqueEmail();
        register("  " + email.toUpperCase() + " ", PASSWORD, PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(email));
        postJson("/auth/email/check", "{\"email\":\"" + email.toUpperCase() + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true));
    }

    @Test
    void emailCheckReturnsFalseForUnknown() throws Exception {
        postJson("/auth/email/check", "{\"email\":\"" + uniqueEmail() + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(false));
    }

    @Test
    void registerWithTakenEmailReturns409() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD, PASSWORD).andExpect(status().isCreated());
        register(email, PASSWORD, PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("email_taken"));
    }

    @Test
    void registerValidatesPasswords() throws Exception {
        register(uniqueEmail(), PASSWORD, "other123")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("password_confirm: passwords_mismatch"));
        register(uniqueEmail(), "short", "short")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("password: weak_password"));
        register("not-an-email", PASSWORD, PASSWORD).andExpect(status().isUnprocessableContent());
    }

    @Test
    void loginReturnsToken() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD, PASSWORD).andExpect(status().isCreated());
        login(email.toUpperCase(), PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token").isString())
                .andExpect(jsonPath("$.user.email").value(email));
    }

    @Test
    void loginWithWrongPasswordOrUnknownEmailReturns401() throws Exception {
        String email = uniqueEmail();
        register(email, PASSWORD, PASSWORD).andExpect(status().isCreated());
        login(email, "wrong-password")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("invalid_credentials"));
        login(uniqueEmail(), PASSWORD).andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpointsRequireValidToken() throws Exception {
        mvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("unauthorized"));
        mvc.perform(get("/auth/me").header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("unauthorized"));
        mvc.perform(post("/auth/logout")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutReturns204() throws Exception {
        String token = tokenFor(uniqueEmail());
        mvc.perform(post("/auth/logout").header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void corsPreflightPassesWithoutToken() throws Exception {
        mvc.perform(options("/auth/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    String tokenFor(String email) throws Exception {
        String body = register(email, PASSWORD, PASSWORD).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("access_token").asString();
    }

    private ResultActions register(String email, String password, String confirm) throws Exception {
        return postJson("/auth/register", "{\"email\":\"" + email + "\",\"password\":\"" + password
                + "\",\"password_confirm\":\"" + confirm + "\"}");
    }

    private ResultActions login(String email, String password) throws Exception {
        return postJson("/auth/login", "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private ResultActions postJson(String path, String body) throws Exception {
        return mvc.perform(post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@test.local";
    }
}
