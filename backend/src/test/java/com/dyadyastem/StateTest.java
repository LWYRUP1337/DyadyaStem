package com.dyadyastem;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.User;
import com.dyadyastem.security.TokenService;

@AutoConfigureMockMvc
class StateTest extends PostgresTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UserDao users;
    @Autowired
    TokenService tokens;

    UUID userId;
    String token;
    UUID projectId;

    @BeforeEach
    void newProject() {
        userId = newUserId();
        token = tokens.issue(userId);
        projectId = insertProject(userId);
    }

    @Test
    void getReturnsDraftDefaults() throws Exception {
        perform(get("/projects/{id}/state", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").isEmpty())
                .andExpect(jsonPath("$.master_volume").value(1.0))
                .andExpect(jsonPath("$.tempo_ratio").value(1.0))
                .andExpect(jsonPath("$.stem_volumes").isEmpty())
                .andExpect(jsonPath("$.loop_start").isEmpty())
                .andExpect(jsonPath("$.loop_end").isEmpty())
                .andExpect(jsonPath("$.speed_ramp_config").isEmpty());
    }

    @Test
    void getReturnsActiveFragmentValues() throws Exception {
        jdbc.update("update project_states set tempo_ratio = 0.7, master_volume = 0.5 where project_id = ?", projectId);
        UUID fragmentId = insertFragment(projectId);
        jdbc.update("update project_states set active_fragment_id = ? where project_id = ?", fragmentId, projectId);

        perform(get("/projects/{id}/state", projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").value(fragmentId.toString()))
                .andExpect(jsonPath("$.master_volume").value(0.9))
                .andExpect(jsonPath("$.tempo_ratio").value(0.85))
                .andExpect(jsonPath("$.stem_volumes.vocals.volume").value(0.8))
                .andExpect(jsonPath("$.stem_volumes.vocals.muted").value(false))
                .andExpect(jsonPath("$.stem_volumes.vocals.solo").value(true))
                .andExpect(jsonPath("$.loop_start").value(84.0))
                .andExpect(jsonPath("$.loop_end").value(110.0))
                .andExpect(jsonPath("$.speed_ramp_config.repeats_to_speedup").value(3))
                .andExpect(jsonPath("$.speed_ramp_config.step_percent").value(5))
                .andExpect(jsonPath("$.speed_ramp_config.max_percent").value(150));
    }

    @Test
    void getReturns404ForForeignProject() throws Exception {
        UUID foreign = insertProject(newUserId());

        perform(get("/projects/{id}/state", foreign))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(get("/projects/{id}/state", projectId)).andExpect(status().isUnauthorized());
    }

    ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    UUID newUserId() {
        return users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
    }

    UUID insertProject(UUID owner) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into projects (id, user_id, name, status, model) values (?, ?, 'Проект', 'ready', 'htdemucs')",
                id, owner);
        jdbc.update("insert into project_states (project_id) values (?)", id);
        return id;
    }

    UUID insertFragment(UUID project) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into fragments (id, project_id, name, loop_start, loop_end, master_volume, tempo_ratio, "
                + "best_tempo_ratio, practice_count, stem_volumes, speed_ramp_config, last_practiced_at) "
                + "values (?, ?, 'Новый фрагмент', 84, 110, 0.9, 0.85, 0.9, 1, "
                + "'{\"vocals\": {\"volume\": 0.8, \"muted\": false, \"solo\": true}}'::jsonb, "
                + "'{\"repeats_to_speedup\": 3, \"step_percent\": 5, \"max_percent\": 150}'::jsonb, "
                + "'2026-10-01T00:00:00Z'::timestamptz)", id, project);
        return id;
    }
}
