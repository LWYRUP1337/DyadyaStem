package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.User;
import com.dyadyastem.queue.CeleryTaskQueue;
import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.ProjectService;
import com.dyadyastem.storage.StorageService;

@AutoConfigureMockMvc
class ProjectDetailsTest extends PostgresTest {

    @MockitoBean
    StorageService storage;
    @MockitoBean
    CeleryTaskQueue queue;

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UserDao users;
    @Autowired
    TokenService tokens;
    @Autowired
    ProjectDao projects;
    @Autowired
    ProjectService projectService;
    @Autowired
    TransactionTemplate transactions;

    UUID userId;
    String token;

    @BeforeEach
    void newUser() {
        userId = newUserId();
        token = tokens.issue(userId);
    }

    @Test
    void renamePersistsTrimmedNameInProjectDetailsAndList() throws Exception {
        UUID id = insertProject(userId, "error", "Previous failure");

        perform(patch("/projects/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  Новое имя  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Новое имя"));

        perform(get("/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Новое имя"))
                .andExpect(jsonPath("$.status").value("error"));
        perform(get("/projects"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects[0].name").value("Новое имя"))
                .andExpect(jsonPath("$.projects[0].error_message").value("Previous failure"));
        verify(queue, never()).processAudio(any());
    }

    @Test
    void renameRejectsInvalidNamesAndForeignProjects() throws Exception {
        UUID id = insertProject(userId, "processing", null);
        for (String body : new String[] {"{}", "{\"name\":\"   \"}", "{\"name\":\"" + "a".repeat(101) + "\"}"}) {
            perform(patch("/projects/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnprocessableContent());
        }

        UUID foreign = insertProject(newUserId(), "ready", null);
        for (UUID unavailable : new UUID[] {foreign, UUID.randomUUID()}) {
            perform(patch("/projects/{id}", unavailable).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"Changed\"}"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("not_found"));
        }
        mvc.perform(patch("/projects/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Changed\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("select name from projects where id = ?", String.class, id)).isEqualTo("Проект");
        assertThat(jdbc.queryForObject("select name from projects where id = ?", String.class, foreign)).isEqualTo("Проект");
    }

    @Test
    void renamePreservesConcurrentWorkerUpdates() {
        UUID id = insertProject(userId, "processing", null);

        transactions.executeWithoutResult(transaction -> {
            projects.findByIdAndUserId(id, userId).orElseThrow();
            CompletableFuture.runAsync(() -> jdbc.update(
                            "update projects set status = 'ready', duration_sec = 193 where id = ?", id))
                    .orTimeout(10, TimeUnit.SECONDS).join();
            projectService.rename(userId, id, "Готовый трек");
        });

        assertThat(jdbc.queryForMap("select name, status, duration_sec from projects where id = ?", id))
                .containsEntry("name", "Готовый трек")
                .containsEntry("status", "ready")
                .containsEntry("duration_sec", 193);
    }

    @Test
    void getReturnsReadyProjectWithTracksInStemOrder() throws Exception {
        UUID id = insertProject(userId, "ready", null);
        jdbc.update("update projects set song_title = 'Песня', model = 'htdemucs_6s', duration_sec = 193 where id = ?", id);
        for (String stem : new String[] {"piano", "other", "vocals", "guitar", "bass", "drums"}) {
            insertTrack(id, stem);
        }
        when(storage.presignGet(anyString()))
                .thenAnswer(inv -> URI.create("http://localhost:3900/dyadyastem/" + inv.getArgument(0)).toURL());

        perform(get("/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Проект"))
                .andExpect(jsonPath("$.song_title").value("Песня"))
                .andExpect(jsonPath("$.status").value("ready"))
                .andExpect(jsonPath("$.model").value("htdemucs_6s"))
                .andExpect(jsonPath("$.duration_sec").value(193))
                .andExpect(jsonPath("$.tracks[*].stem_type")
                        .value(contains("vocals", "drums", "bass", "other", "guitar", "piano")))
                .andExpect(jsonPath("$.tracks[0].id").isString())
                .andExpect(jsonPath("$.tracks[0].url")
                        .value("http://localhost:3900/dyadyastem/stems/" + id + "/vocals.mp3"));
    }

    @Test
    void getReturnsEmptyTracksUntilReady() throws Exception {
        UUID id = insertProject(userId, "processing", null);
        insertTrack(id, "vocals");

        perform(get("/projects/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("processing"))
                .andExpect(jsonPath("$.song_title").isEmpty())
                .andExpect(jsonPath("$.duration_sec").isEmpty())
                .andExpect(jsonPath("$.tracks").isEmpty());
        verify(storage, never()).presignGet(anyString());
    }

    @Test
    void getReturns404ForForeignOrMissingProject() throws Exception {
        UUID foreign = insertProject(newUserId(), "ready", null);

        perform(get("/projects/{id}", foreign))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
        perform(get("/projects/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    void statusHasErrorMessageOnlyForError() throws Exception {
        UUID processing = insertProject(userId, "processing", null);
        UUID ready = insertProject(userId, "ready", null);
        UUID failed = insertProject(userId, "error", "Трек длиннее 10 минут");

        perform(get("/projects/{id}/status", processing))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("processing"))
                .andExpect(jsonPath("$.error_message").doesNotExist());
        perform(get("/projects/{id}/status", ready))
                .andExpect(jsonPath("$.status").value("ready"))
                .andExpect(jsonPath("$.error_message").doesNotExist());
        perform(get("/projects/{id}/status", failed))
                .andExpect(jsonPath("$.status").value("error"))
                .andExpect(jsonPath("$.error_message").value("Трек длиннее 10 минут"));
    }

    @Test
    void statusReturns404ForForeignProject() throws Exception {
        UUID foreign = insertProject(newUserId(), "processing", null);
        perform(get("/projects/{id}/status", foreign))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
    }

    @Test
    void retryRestartsFailedProjectAfterCommit() throws Exception {
        UUID id = insertProject(userId, "error", "Обработка прервалась, попробуйте ещё раз");
        AtomicReference<String> statusWhenQueued = new AtomicReference<>();
        doAnswer(inv -> {
            statusWhenQueued.set(jdbc.queryForObject("select status from projects where id = ?", String.class,
                    (UUID) inv.getArgument(0)));
            return null;
        }).when(queue).processAudio(any());

        perform(post("/projects/{id}/retry", id))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("processing"));

        verify(queue).processAudio(id);
        assertThat(statusWhenQueued.get()).isEqualTo("processing");
        Map<String, Object> row = jdbc.queryForMap("select status, error_message from projects where id = ?", id);
        assertThat(row.get("status")).isEqualTo("processing");
        assertThat(row.get("error_message")).isNull();
    }

    @Test
    void retryReturns409WhenProjectIsNotInError() throws Exception {
        UUID ready = insertProject(userId, "ready", null);
        UUID processing = insertProject(userId, "processing", null);

        perform(post("/projects/{id}/retry", ready))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("not_in_error"));
        perform(post("/projects/{id}/retry", processing)).andExpect(status().isConflict());
        verify(queue, never()).processAudio(any());
        assertThat(jdbc.queryForObject("select status from projects where id = ?", String.class, ready))
                .isEqualTo("ready");
    }

    @Test
    void retryRespectsProcessingLimit() throws Exception {
        UUID id = insertProject(userId, "error", "Previous failure");
        for (int i = 0; i < 10; i++) {
            insertProject(userId, "processing", null);
        }

        perform(post("/projects/{id}/retry", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("too_many_processing"));
        verify(queue, never()).processAudio(any());
        assertThat(jdbc.queryForObject("select status from projects where id = ?", String.class, id))
                .isEqualTo("error");
    }

    @Test
    void concurrentRetriesQueueOnlyOneProjectWhenOneSlotRemains() throws Exception {
        UUID firstId = insertProject(userId, "error", "Previous failure");
        UUID secondId = insertProject(userId, "error", "Previous failure");
        for (int i = 0; i < 9; i++) {
            insertProject(userId, "processing", null);
        }

        CountDownLatch ready = new CountDownLatch(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> retryWhenReady(firstId, ready));
            var second = executor.submit(() -> retryWhenReady(secondId, ready));
            int firstStatus = first.get(10, TimeUnit.SECONDS);
            int secondStatus = second.get(10, TimeUnit.SECONDS);

            assertThat(new int[] {firstStatus, secondStatus}).containsExactlyInAnyOrder(202, 409);
            UUID acceptedId = firstStatus == 202 ? firstId : secondId;
            UUID rejectedId = firstStatus == 409 ? firstId : secondId;
            verify(queue).processAudio(acceptedId);
            verify(queue, never()).processAudio(rejectedId);
            assertThat(jdbc.queryForObject("select count(*) from projects where user_id = ? and status = 'processing'",
                    Integer.class, userId)).isEqualTo(10);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void retryReturns404ForForeignProject() throws Exception {
        UUID foreign = insertProject(newUserId(), "error", "Ошибка");

        perform(post("/projects/{id}/retry", foreign))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
        verify(queue, never()).processAudio(any());
        assertThat(jdbc.queryForObject("select status from projects where id = ?", String.class, foreign))
                .isEqualTo("error");
    }

    @Test
    void deleteRemovesProjectRowsAndFiles() throws Exception {
        UUID id = insertProject(userId, "ready", null);
        insertTrack(id, "vocals");
        jdbc.update("insert into fragments (id, project_id, name, loop_start, loop_end) values (?, ?, 'Фрагмент', 0, 5)",
                UUID.randomUUID(), id);

        perform(delete("/projects/{id}", id)).andExpect(status().isNoContent());

        assertThat(rows("projects", "id", id)).isZero();
        assertThat(rows("tracks", "project_id", id)).isZero();
        assertThat(rows("project_states", "project_id", id)).isZero();
        assertThat(rows("fragments", "project_id", id)).isZero();
        verify(storage).delete("sources/" + id + ".mp3");
        verify(storage).deletePrefix("stems/" + id + "/");
    }

    @Test
    void deleteAttemptsStemCleanupWhenDeletingTheSourceFails() throws Exception {
        UUID id = insertProject(userId, "ready", null);
        doThrow(new IllegalStateException("source deletion failed")).when(storage).delete(StorageService.sourceKey(id));

        perform(delete("/projects/{id}", id)).andExpect(status().isNoContent());

        assertThat(rows("projects", "id", id)).isZero();
        verify(storage).deletePrefix(StorageService.stemsPrefix(id));
    }

    @Test
    void deleteWorksForProcessingProject() throws Exception {
        UUID id = insertProject(userId, "processing", null);

        perform(delete("/projects/{id}", id)).andExpect(status().isNoContent());

        assertThat(rows("projects", "id", id)).isZero();
    }

    @Test
    void deleteReturns404ForForeignProject() throws Exception {
        UUID foreign = insertProject(newUserId(), "ready", null);

        perform(delete("/projects/{id}", foreign))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("not_found"));
        assertThat(rows("projects", "id", foreign)).isEqualTo(1);
        verify(storage, never()).delete(anyString());
        verify(storage, never()).deletePrefix(anyString());
    }

    @Test
    void requiresToken() throws Exception {
        UUID id = insertProject(userId, "ready", null);
        mvc.perform(get("/projects/{id}", id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/projects/{id}/status", id)).andExpect(status().isUnauthorized());
        mvc.perform(post("/projects/{id}/retry", id)).andExpect(status().isUnauthorized());
        mvc.perform(delete("/projects/{id}", id)).andExpect(status().isUnauthorized());
    }

    private int retryWhenReady(UUID id, CountDownLatch ready) throws Exception {
        ready.countDown();
        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        return perform(post("/projects/{id}/retry", id)).andReturn().getResponse().getStatus();
    }

    ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    UUID newUserId() {
        return users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
    }

    UUID insertProject(UUID owner, String status, String error) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into projects (id, user_id, name, status, model, error_message, source_file_key) "
                + "values (?, ?, 'Проект', ?, 'htdemucs', ?, ?)", id, owner, status, error, "sources/" + id + ".mp3");
        jdbc.update("insert into project_states (project_id) values (?)", id);
        return id;
    }

    long rows(String table, String column, UUID id) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?", Long.class, id);
    }

    void insertTrack(UUID projectId, String stem) {
        jdbc.update("insert into tracks (id, project_id, stem_type, file_key) values (?, ?, ?, ?)",
                UUID.randomUUID(), projectId, stem, "stems/" + projectId + "/" + stem + ".mp3");
    }
}
