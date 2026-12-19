package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
                .andExpect(jsonPath("$.master_volume").value(0.6))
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
    void rule1RejectsPatchWithoutActiveFragmentId() throws Exception {
        patchState("{\"tempo_ratio\": 1.2}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("active_fragment_id: required"));
        assertThat(draft("tempo_ratio")).isEqualTo(1.0);
    }

    @Test
    void rule2UpdatesOnlySentDraftFields() throws Exception {
        jdbc.update("update project_states set master_volume = 0.5 where project_id = ?", projectId);

        patchState("{\"active_fragment_id\": null, \"tempo_ratio\": 1.1}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").isEmpty())
                .andExpect(jsonPath("$.tempo_ratio").value(1.1))
                .andExpect(jsonPath("$.master_volume").value(0.5));
        assertThat(draft("tempo_ratio")).isEqualTo(1.1);
        assertThat(draft("master_volume")).isEqualTo(0.5);
    }

    @Test
    void rule2ReplacesStemVolumesWhole() throws Exception {
        patchState("{\"active_fragment_id\": null, \"stem_volumes\": {"
                + "\"vocals\": {\"volume\": 0.8, \"muted\": false, \"solo\": false}, "
                + "\"drums\": {\"volume\": 1.0, \"muted\": true, \"solo\": false}}}")
                .andExpect(status().isOk());

        patchState("{\"active_fragment_id\": null, \"stem_volumes\": {"
                + "\"bass\": {\"volume\": 0.3, \"muted\": false, \"solo\": true}}}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stem_volumes.bass.volume").value(0.3))
                .andExpect(jsonPath("$.stem_volumes.bass.solo").value(true))
                .andExpect(jsonPath("$.stem_volumes.vocals").doesNotExist())
                .andExpect(jsonPath("$.stem_volumes.drums").doesNotExist());
    }

    @Test
    void rule2ExplicitNullClearsDraftLoop() throws Exception {
        patchState("{\"active_fragment_id\": null, \"loop_start\": 10.5, \"loop_end\": 20}")
                .andExpect(jsonPath("$.loop_start").value(10.5))
                .andExpect(jsonPath("$.loop_end").value(20.0));

        patchState("{\"active_fragment_id\": null, \"loop_start\": null, \"loop_end\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loop_start").isEmpty())
                .andExpect(jsonPath("$.loop_end").isEmpty());
        assertThat(draft("loop_start")).isNull();
    }

    @Test
    void rule3WritesToActiveFragmentAndKeepsDraft() throws Exception {
        UUID fragmentId = insertFragment(projectId);
        jdbc.update("update project_states set active_fragment_id = ? where project_id = ?", fragmentId, projectId);

        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"tempo_ratio\": 0.95, \"loop_start\": 80}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").value(fragmentId.toString()))
                .andExpect(jsonPath("$.tempo_ratio").value(0.95))
                .andExpect(jsonPath("$.loop_start").value(80.0))
                .andExpect(jsonPath("$.loop_end").value(110.0))
                .andExpect(jsonPath("$.master_volume").value(0.9));

        Map<String, Object> fragment = fragment(fragmentId);
        assertThat(fragment.get("tempo_ratio")).isEqualTo(0.95);
        assertThat(fragment.get("best_tempo_ratio")).isEqualTo(0.95);
        assertThat(fragment.get("practice_count")).isEqualTo(1);
        assertThat(lastPracticed(fragmentId)).isAfter(Instant.parse("2026-10-01T00:00:00Z"));
        assertThat(draft("tempo_ratio")).isEqualTo(1.0);
        assertThat(draft("loop_start")).isNull();
        assertThat(activeFragment()).isEqualTo(fragmentId);
    }

    @Test
    void rule3KeepsBestTempoAsMaximum() throws Exception {
        UUID fragmentId = insertFragment(projectId);

        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"tempo_ratio\": 1.2}").andExpect(status().isOk());
        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"tempo_ratio\": 0.8}").andExpect(status().isOk());

        assertThat(fragment(fragmentId).get("tempo_ratio")).isEqualTo(0.8);
        assertThat(fragment(fragmentId).get("best_tempo_ratio")).isEqualTo(1.2);
    }

    @Test
    void delayedAutosavesKeepTheSelectedFragmentAndUpdateTheirOriginalContext() throws Exception {
        UUID previous = insertFragment(projectId);
        UUID selected = insertFragment(projectId);
        patchState("{\"active_fragment_id\":\"" + previous + "\"}").andExpect(status().isOk());
        patchState("{\"active_fragment_id\":\"" + selected + "\"}").andExpect(status().isOk());

        patchState("{\"active_fragment_id\":\"" + previous + "\",\"tempo_ratio\":1.2}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").value(selected.toString()))
                .andExpect(jsonPath("$.tempo_ratio").value(0.85));
        patchState("{\"active_fragment_id\":null,\"master_volume\":0.5}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").value(selected.toString()))
                .andExpect(jsonPath("$.master_volume").value(0.9));

        assertThat(activeFragment()).isEqualTo(selected);
        assertThat(fragment(previous).get("tempo_ratio")).isEqualTo(1.2);
        assertThat(draft("master_volume")).isEqualTo(0.5);
    }

    @Test
    void rule4OpeningFragmentMovesPointerAndCountsPractice() throws Exception {
        UUID fragmentId = insertFragment(projectId);
        jdbc.update("update project_states set tempo_ratio = 0.7 where project_id = ?", projectId);

        patchState("{\"active_fragment_id\": \"" + fragmentId + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").value(fragmentId.toString()))
                .andExpect(jsonPath("$.tempo_ratio").value(0.85))
                .andExpect(jsonPath("$.loop_start").value(84.0));

        Map<String, Object> fragment = fragment(fragmentId);
        assertThat(fragment.get("practice_count")).isEqualTo(2);
        assertThat(lastPracticed(fragmentId)).isAfter(Instant.parse("2026-10-01T00:00:00Z"));
        assertThat(fragment.get("tempo_ratio")).isEqualTo(0.85);
        assertThat(fragment.get("best_tempo_ratio")).isEqualTo(0.9);
        assertThat(activeFragment()).isEqualTo(fragmentId);
        assertThat(draft("tempo_ratio")).isEqualTo(0.7);
    }

    @Test
    void rule4LeavingToDraftOverwritesNothing() throws Exception {
        UUID fragmentId = insertFragment(projectId);
        jdbc.update("update project_states set tempo_ratio = 0.7, active_fragment_id = ? where project_id = ?",
                fragmentId, projectId);

        patchState("{\"active_fragment_id\": null}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active_fragment_id").isEmpty())
                .andExpect(jsonPath("$.tempo_ratio").value(0.7))
                .andExpect(jsonPath("$.loop_start").isEmpty());

        assertThat(activeFragment()).isNull();
        assertThat(draft("tempo_ratio")).isEqualTo(0.7);
        assertThat(fragment(fragmentId).get("tempo_ratio")).isEqualTo(0.85);
        assertThat(fragment(fragmentId).get("practice_count")).isEqualTo(1);
    }

    @Test
    void rule4AutosaveDoesNotCountAsOpening() throws Exception {
        UUID fragmentId = insertFragment(projectId);

        patchState("{\"active_fragment_id\": \"" + fragmentId + "\"}").andExpect(status().isOk());
        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"tempo_ratio\": 0.9}").andExpect(status().isOk());
        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"master_volume\": 0.6}").andExpect(status().isOk());

        assertThat(fragment(fragmentId).get("practice_count")).isEqualTo(2);
    }

    @Test
    void rule4Returns404ForFragmentOfAnotherProject() throws Exception {
        UUID foreignFragment = insertFragment(insertProject(userId));

        patchState("{\"active_fragment_id\": \"" + foreignFragment + "\"}")
                .andExpect(status().isNotFound());
        assertThat(activeFragment()).isNull();
        assertThat(fragment(foreignFragment).get("practice_count")).isEqualTo(1);
    }

    @Test
    void patchReturns404ForFragmentOfAnotherProject() throws Exception {
        UUID otherProject = insertProject(userId);
        UUID foreignFragment = insertFragment(otherProject);

        patchState("{\"active_fragment_id\": \"" + foreignFragment + "\", \"tempo_ratio\": 1.1}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
        assertThat(fragment(foreignFragment).get("tempo_ratio")).isEqualTo(0.85);
    }

    @Test
    void patchReturns404ForForeignProject() throws Exception {
        UUID foreign = insertProject(newUserId());

        perform(patch("/projects/{id}/state", foreign).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active_fragment_id\": null}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchValidatesLimits() throws Exception {
        patchState("{\"active_fragment_id\": null, \"loop_start\": 10, \"loop_end\": 10.5}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("loop_end: loop_too_short"));
        patchState("{\"active_fragment_id\": null, \"loop_start\": -1, \"loop_end\": 5}")
                .andExpect(jsonPath("$.detail").value("loop_start: out_of_range"));
        patchState("{\"active_fragment_id\": null, \"loop_start\": 10}")
                .andExpect(jsonPath("$.detail").value("loop_end: required"));
        patchState("{\"active_fragment_id\": null, \"master_volume\": 1.5}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("master_volume: out_of_range"));
        patchState("{\"active_fragment_id\": null, \"tempo_ratio\": 0}")
                .andExpect(jsonPath("$.detail").value("tempo_ratio: out_of_range"));
        patchState("{\"active_fragment_id\": null, \"speed_ramp_config\": "
                + "{\"repeats_to_speedup\": 3, \"step_percent\": 30, \"max_percent\": 150}}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("speed_ramp_config.step_percent: out_of_range"));
        assertThat(draft("loop_start")).isNull();
        assertThat(draft("master_volume")).isEqualTo(0.6);
    }

    @Test
    void patchRejectsClearingFragmentLoop() throws Exception {
        UUID fragmentId = insertFragment(projectId);

        patchState("{\"active_fragment_id\": \"" + fragmentId + "\", \"loop_start\": null}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("loop_start: required"));
    }

    @Test
    void savedSpeedRampIsReturned() throws Exception {
        patchState("{\"active_fragment_id\": null, \"speed_ramp_config\": "
                + "{\"repeats_to_speedup\": 3, \"step_percent\": 5, \"max_percent\": 150}}")
                .andExpect(status().isOk());

        perform(get("/projects/{id}/state", projectId))
                .andExpect(jsonPath("$.speed_ramp_config.repeats_to_speedup").value(3))
                .andExpect(jsonPath("$.speed_ramp_config.step_percent").value(5))
                .andExpect(jsonPath("$.speed_ramp_config.max_percent").value(150));
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(get("/projects/{id}/state", projectId)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/projects/{id}/state", projectId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"active_fragment_id\": null}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fragmentCrudPreservesSnapshotAndDatabaseClearsActivePointer() throws Exception {
        UUID older = insertFragment(projectId);
        String collection = "/projects/{id}/fragments";
        String item = collection + "/{fragment_id}";
        perform(post(collection, projectId).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Chorus","loop_start":3,"loop_end":4,"master_volume":0.8,"tempo_ratio":0.75,
                 "speed_ramp_config":{"repeats_to_speedup":1,"step_percent":25,"max_percent":150}}
                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.project_id").value(projectId.toString()))
                .andExpect(jsonPath("$.best_tempo_ratio").value(0.75))
                .andExpect(jsonPath("$.practice_count").value(1))
                .andExpect(jsonPath("$.created_at").isNotEmpty())
                .andExpect(jsonPath("$.speed_ramp_config.step_percent").value(25));
        assertThat(activeFragment()).isNull();
        UUID created = jdbc.queryForObject("select id from fragments where project_id = ? and name = 'Chorus'",
                UUID.class, projectId);
        perform(get(collection, projectId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fragments[0].id").value(created.toString()))
                .andExpect(jsonPath("$.fragments[1].id").value(older.toString()))
                .andExpect(jsonPath("$.fragments[0].practice_count").doesNotExist());
        perform(get(item, projectId, created))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.practice_count").value(1));
        patchState("{\"active_fragment_id\":\"" + created + "\"}").andExpect(status().isOk());
        Instant practiced = lastPracticed(created);
        perform(patch(item, projectId, created).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Bridge\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bridge"))
                .andExpect(jsonPath("$.practice_count").value(2));
        assertThat(lastPracticed(created)).isEqualTo(practiced);
        perform(delete(item, projectId, created)).andExpect(status().isNoContent());
        assertThat(activeFragment()).isNull();
        perform(get(item, projectId, created)).andExpect(status().isNotFound());
    }

    @Test
    void fragmentCrudRejectsInvalidInputAndForeignResources() throws Exception {
        String collection = "/projects/{id}/fragments";
        String item = collection + "/{fragment_id}";
        String invalid = """
                {"name":"Chorus","loop_start":3,"loop_end":3.5,"master_volume":1,"tempo_ratio":1}
                """;
        perform(post(collection, projectId).contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("loop_end: loop_too_short"));
        String invalidRamp = """
                {"name":"Chorus","loop_start":3,"loop_end":4,"master_volume":1,"tempo_ratio":1,
                 "speed_ramp_config":{"repeats_to_speedup":11,"step_percent":5,"max_percent":150}}
                """;
        perform(post(collection, projectId).contentType(MediaType.APPLICATION_JSON).content(invalidRamp))
                .andExpect(status().isUnprocessableContent());
        UUID fragment = insertFragment(projectId);
        perform(patch(item, projectId, fragment).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"   \"}"))
                .andExpect(status().isUnprocessableContent());
        UUID foreignProject = insertProject(newUserId());
        perform(get(collection, foreignProject)).andExpect(status().isNotFound());
        perform(delete(item, projectId, insertFragment(foreignProject))).andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidMixerValuesWithoutSavingThem() throws Exception {
        for (String mixer : new String[] {
                "{\"vocals\":{\"volume\":1.1,\"muted\":false,\"solo\":false}}",
                "{\"bass\":{\"volume\":0.5,\"muted\":true}}",
                "{\"unknown\":{\"volume\":1,\"muted\":false,\"solo\":false}}",
                "{\"drums\":null}"
        }) {
            patchState("{\"active_fragment_id\":null,\"stem_volumes\":" + mixer + "}")
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").isString());
        }
        assertThat(draft("stem_volumes")).isNull();
    }

    @Test
    void rejectsFractionalSpeedRampAndNonFiniteTempo() throws Exception {
        patchState("""
                {"active_fragment_id":null,
                 "speed_ramp_config":{"repeats_to_speedup":2.5,"step_percent":5,"max_percent":120}}
                """).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("validation_error"));
        patchState("{\"active_fragment_id\":null,\"tempo_ratio\":1e999}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("tempo_ratio: out_of_range"));
        assertThat(draft("tempo_ratio")).isEqualTo(1.0);
    }

    @Test
    void fragmentCreationRejectsInvalidMixerValues() throws Exception {
        perform(post("/projects/{id}/fragments", projectId).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Chorus","loop_start":3,"loop_end":4,"master_volume":1,"tempo_ratio":1,
                 "stem_volumes":{"vocals":{"volume":-0.1,"muted":false,"solo":false}}}
                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").isString());
    }

    ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    ResultActions patchState(String body) throws Exception {
        return perform(patch("/projects/{id}/state", projectId).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    Object draft(String column) {
        return jdbc.queryForObject("select " + column + " from project_states where project_id = ?", Object.class,
                projectId);
    }

    UUID activeFragment() {
        return jdbc.queryForObject("select active_fragment_id from project_states where project_id = ?", UUID.class,
                projectId);
    }

    Map<String, Object> fragment(UUID id) {
        return jdbc.queryForMap("select * from fragments where id = ?", id);
    }

    Instant lastPracticed(UUID fragmentId) {
        return jdbc.queryForObject("select last_practiced_at from fragments where id = ?", Timestamp.class, fragmentId)
                .toInstant();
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
