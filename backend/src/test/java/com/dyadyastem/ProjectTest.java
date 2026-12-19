package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.User;
import com.dyadyastem.queue.CeleryTaskQueue;
import com.dyadyastem.security.TokenService;
import com.dyadyastem.storage.StorageService;

import tools.jackson.databind.json.JsonMapper;

/** БЭК-2.2: {@code POST /projects} (файл) и {@code GET /projects}. Garage и Redis заменены моками. */
@AutoConfigureMockMvc
class ProjectTest extends PostgresTest {

    @MockitoBean
    StorageService storage;
    @MockitoBean
    CeleryTaskQueue queue;

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    UserDao users;
    @Autowired
    TokenService tokens;

    UUID userId;
    String token;

    @BeforeEach
    void newUser() {
        userId = users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
        token = tokens.issue(userId);
    }

    @Test
    void createStoresProjectUploadsSourceAndQueuesTaskAfterCommit() throws Exception {
        // в момент постановки задачи проект уже должен быть закоммичен, иначе воркер его не найдёт
        AtomicLong visibleWhenQueued = new AtomicLong(-1);
        doAnswer(inv -> {
            visibleWhenQueued.set(jdbc.queryForObject("select count(*) from projects where id = ?", Long.class,
                    (UUID) inv.getArgument(0)));
            return null;
        }).when(queue).processAudio(any());

        byte[] mp3 = mp3(5);
        String body = create(upload(mp3).param("name", "  Untitled1 ").param("song_title", "Песня"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("processing"))
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(body).get("id").asString());

        verify(storage).putMp3(eq("sources/" + id + ".mp3"), any(), eq((long) mp3.length));
        verify(queue).processAudio(id);
        assertThat(visibleWhenQueued.get()).isEqualTo(1);

        var row = jdbc.queryForMap("select * from projects where id = ?", id);
        assertThat(row).containsEntry("name", "Untitled1")
                .containsEntry("song_title", "Песня")
                .containsEntry("status", "processing")
                .containsEntry("model", "htdemucs")
                .containsEntry("source_file_key", "sources/" + id + ".mp3")
                .containsEntry("user_id", userId);
        // черновик workspace создаётся в той же транзакции со значениями по умолчанию
        assertThat(jdbc.queryForObject("select tempo_ratio from project_states where project_id = ?", Double.class, id))
                .isEqualTo(1.0);
        assertThat(jdbc.queryForObject("select master_volume from project_states where project_id = ?", Double.class, id))
                .isEqualTo(0.6);
    }

    @Test
    void storesAdditionalMediaForWorkerValidation() throws Exception {
        for (String extension : new String[] {"wav", "flac", "m4a", "ogg", "mp4"}) {
            byte[] content = extension.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            UUID id = UUID.fromString(acceptedId(create(multipart("/projects")
                    .file(new MockMultipartFile("file", "track." + extension, "application/octet-stream", content))
                    .param("name", "Track").param("model", "htdemucs"))));
            String key = "sources/" + id + ".media";
            verify(storage).putMedia(eq(key), any(), eq((long) content.length));
            verify(queue).processAudio(id);
            assertThat(jdbc.queryForObject("select source_file_key from projects where id = ?", String.class, id))
                    .isEqualTo(key);
        }
    }

    @Test
    void rejectsYouTubeAndSpotifyPagesBeforeQueueing() throws Exception {
        for (String url : new String[] {"https://www.youtube.com/watch?v=video", "https://youtu.be/video",
                "https://open.spotify.com/track/song", "https://spotify.link/song"}) {
            create(multipart("/projects").param("name", "Imported").param("model", "htdemucs")
                    .param("source_url", url))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").value("unsupported_media_source"));
        }
        verifyNothingCreated();
    }

    @Test
    void listReturnsOnlyOwnProjectsNewestFirst() throws Exception {
        UUID older = insertProject(userId, "Старый", "error", "Трек длиннее 10 минут", "2026-10-09T12:00:00Z");
        UUID newer = insertProject(userId, "Новый", "ready", null, "2026-10-10T18:30:00Z");
        jdbc.update("update projects set model = 'htdemucs_6s' where id = ?", newer);
        UUID otherUser = users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
        insertProject(otherUser, "Чужой", "ready", null, "2026-10-11T00:00:00Z");

        mvc.perform(get("/projects").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.projects.length()").value(2))
                .andExpect(jsonPath("$.projects[0].id").value(newer.toString()))
                .andExpect(jsonPath("$.projects[0].status").value("ready"))
                .andExpect(jsonPath("$.projects[0].model").value("htdemucs_6s"))
                .andExpect(jsonPath("$.projects[0].duration_sec").value(193))
                .andExpect(jsonPath("$.projects[0].error_message").isEmpty())
                .andExpect(jsonPath("$.projects[0].created_at").value("2026-10-10T18:30:00Z"))
                .andExpect(jsonPath("$.projects[1].id").value(older.toString()))
                .andExpect(jsonPath("$.projects[1].model").value("htdemucs"))
                .andExpect(jsonPath("$.projects[1].error_message").value("Трек длиннее 10 минут"));
    }

    @Test
    void createsProjectFromUrlAndQueuesItAfterCommit() throws Exception {
        String url = "https://example.com/song.mp3?version=1";
        AtomicReference<String> visibleWhenQueued = new AtomicReference<>();
        doAnswer(invocation -> {
            visibleWhenQueued.set(jdbc.queryForObject("select source_url from projects where id = ?",
                    String.class, (UUID) invocation.getArgument(0)));
            return null;
        }).when(queue).processAudio(any());

        UUID id = UUID.fromString(acceptedId(create(multipart("/projects")
                .param("name", "Imported").param("model", "htdemucs_6s")
                .param("song_title", "Song").param("source_url", url))));

        assertThat(visibleWhenQueued.get()).isEqualTo(url);
        assertThat(jdbc.queryForMap("select model, song_title, file_hash, source_file_key from projects where id = ?", id))
                .containsEntry("model", "htdemucs_6s").containsEntry("song_title", "Song")
                .containsEntry("file_hash", null).containsEntry("source_file_key", null);
        assertThat(jdbc.queryForObject("select count(*) from project_states where project_id = ?", Long.class, id))
                .isEqualTo(1);
        verify(queue).processAudio(id);
        verify(storage, never()).putMp3(anyString(), any(), anyLong());
    }

    @Test
    void requiresExactlyOneSource() throws Exception {
        create(multipart("/projects").param("name", "Imported").param("model", "htdemucs"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("exactly_one_source_required"));
        create(upload(mp3(1)).param("source_url", "https://example.com/song.mp3"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("exactly_one_source_required"));
        verifyNothingCreated();
    }

    @Test
    void rejectsInvalidSourceUrls() throws Exception {
        for (String url : new String[] {"", "ftp://example.com/song.mp3", "https:/song.mp3",
                "https://user:password@example.com/song.mp3", "https://example.com/" + "a".repeat(2048)}) {
            create(multipart("/projects").param("name", "Imported").param("model", "htdemucs")
                            .param("source_url", url))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.detail").isString());
        }
        verifyNothingCreated();
    }

    @Test
    void rejectsFileThatIsNotMp3() throws Exception {
        create(upload("definitely not an mp3".getBytes()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("invalid_mp3"));
        verifyNothingCreated();
    }

    @Test
    void rejectsTrackLongerThanTenMinutes() throws Exception {
        create(upload(mp3(601)))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.detail").value("file_too_large"));
        verifyNothingCreated();
    }

    @Test
    void rejectsMp3JustAboveTheDurationLimitBeforeStorage() throws Exception {
        byte[] slightlyOverLimit = Arrays.copyOf(mp3(601), 600 * 4000 + 12 * 104);

        create(upload(slightlyOverLimit))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.detail").value("file_too_large"));
        verifyNothingCreated();
        verify(storage, never()).putMp3(anyString(), any(), anyLong());
    }

    @Test
    void acceptsValidMp3ShorterThanHalfASecond() throws Exception {
        create(upload(Arrays.copyOf(mp3(1), 15 * 104))).andExpect(status().isAccepted());
    }

    @Test
    void failedSourceUploadRollsBackProjectAndAttemptsToRemoveTheObject() throws Exception {
        AtomicReference<String> sourceKey = new AtomicReference<>();
        doAnswer(invocation -> {
            sourceKey.set(invocation.getArgument(0));
            throw new IllegalStateException("storage failed after accepting the object");
        }).when(storage).putMp3(anyString(), any(), anyLong());

        create(upload(mp3(2)))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("internal_error"));

        assertThat(sourceKey.get()).startsWith("sources/");
        verify(storage).delete(sourceKey.get());
        verifyNothingCreated();
    }

    @Test
    void rejectsFileLargerThan25Mb() throws Exception {
        create(upload(new byte[25 * 1024 * 1024 + 1]))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.detail").value("file_too_large"));
        verifyNothingCreated();
    }

    @Test
    void validatesFormFields() throws Exception {
        byte[] mp3 = mp3(2);
        create(multipart("/projects").file(file(mp3)).param("model", "htdemucs"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("name: required"));
        create(upload(mp3).param("name", "x".repeat(101)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("name: too_long"));
        create(upload(mp3).param("name", "   "))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("name: required"));
        create(upload(mp3).param("song_title", "x".repeat(101)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("song_title: too_long"));
        create(multipart("/projects").file(file(mp3)).param("name", "Untitled1").param("model", "mdx"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("model: invalid_value"));
        verifyNothingCreated();
    }

    @Test
    void rejectsEleventhProcessingProject() throws Exception {
        for (int i = 0; i < 10; i++) {
            insertProject(userId, "p" + i, "processing", null, "2026-10-10T18:30:00Z");
        }
        // готовые и упавшие проекты в лимит не входят
        insertProject(userId, "done", "ready", null, "2026-10-10T18:30:00Z");

        create(upload(mp3(2)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("too_many_processing"));
        verify(storage, never()).putMp3(anyString(), any(), anyLong());
        verify(queue, never()).processAudio(any());
    }

    @Test
    void marksProjectErrorWhenQueueIsUnavailable() throws Exception {
        doThrow(new IllegalStateException("redis is down")).when(queue).processAudio(any());

        String body = create(upload(mp3(2)))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(json.readTree(body).get("id").asString());

        var row = jdbc.queryForMap("select status, error_message from projects where id = ?", id);
        assertThat(row.get("status")).isEqualTo("error");
        assertThat((String) row.get("error_message")).contains("Повторить");
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(get("/projects")).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/projects").file(file(mp3(2))).param("name", "x").param("model", "htdemucs"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateReturnsExistingErrorWithoutStoringOrQueueingAgain() throws Exception {
        byte[] content = mp3(3);
        String id = acceptedId(create(upload(content)));
        jdbc.update("update projects set status = 'error' where id = ?", UUID.fromString(id));

        create(multipart("/projects")
                .file(new MockMultipartFile("file", "renamed.mp3", "audio/mpeg", content))
                .param("model", "htdemucs").param("name", "Renamed project"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("duplicate_project"))
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.status").value("error"));
        assertThat(jdbc.queryForObject("select file_hash from projects where id = ?", String.class, UUID.fromString(id)))
                .isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content)));
        verifySingleUpload();
    }

    @Test
    void concurrentUploadsCreateAndQueueOnlyOneProject() throws Exception {
        byte[] content = mp3(3);
        CountDownLatch storing = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        doAnswer(invocation -> {
            storing.countDown();
            assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(storage).putMp3(anyString(), any(), anyLong());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            var first = executor.submit(() -> acceptedId(create(upload(content))));
            assertThat(storing.await(10, TimeUnit.SECONDS)).isTrue();
            CountDownLatch started = new CountDownLatch(1);
            var second = executor.submit(() -> {
                started.countDown();
                return create(upload(content)).andExpect(status().isConflict())
                        .andExpect(jsonPath("$.detail").value("duplicate_project"))
                        .andReturn().getResponse().getContentAsString();
            });
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
            release.countDown();
            assertThat(json.readTree(second.get(10, TimeUnit.SECONDS)).get("id").asString())
                    .isEqualTo(first.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
        verifySingleUpload();
    }

    @Test
    void sameFileCanBeUploadedWithDifferentModels() throws Exception {
        byte[] content = mp3(3);
        String first = acceptedId(create(upload(content)));
        String second = acceptedId(create(multipart("/projects").file(file(content))
                .param("model", "htdemucs_6s").param("name", "Six stems")));
        verifyTwoUploads(first, second);
    }

    @Test
    void sameFileCanBeUploadedByDifferentUsers() throws Exception {
        byte[] content = mp3(3);
        String first = acceptedId(create(upload(content)));
        UUID other = users.insert(new User(UUID.randomUUID() + "@test.local", "hash")).getId();
        String second = acceptedId(mvc.perform(upload(content).header("Authorization", "Bearer " + tokens.issue(other))));
        verifyTwoUploads(first, second);
    }

    private String acceptedId(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString())
                .get("id").asString();
    }

    private void verifySingleUpload() {
        assertThat(jdbc.queryForObject("select count(*) from projects where user_id = ?", Long.class, userId))
                .isEqualTo(1);
        verify(storage, times(1)).putMp3(anyString(), any(), anyLong());
        verify(queue, times(1)).processAudio(any());
    }

    private void verifyTwoUploads(String first, String second) {
        assertThat(second).isNotEqualTo(first);
        verify(queue).processAudio(UUID.fromString(first));
        verify(queue).processAudio(UUID.fromString(second));
    }

    private ResultActions create(MockMultipartHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.header("Authorization", "Bearer " + token));
    }

    /** Запрос с файлом, моделью и именем по умолчанию; поля можно переопределить через {@code param}. */
    private MockMultipartHttpServletRequestBuilder upload(byte[] content) {
        MockMultipartHttpServletRequestBuilder request = multipart("/projects").file(file(content));
        request.param("model", "htdemucs");
        // имя «Untitled1» подставляется, только если тест не передал своё
        request.with(r -> {
            if (r.getParameter("name") == null) {
                r.addParameter("name", "Untitled1");
            }
            return r;
        });
        return request;
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "track.mp3", "audio/mpeg", content);
    }

    private void verifyNothingCreated() {
        assertThat(jdbc.queryForObject("select count(*) from projects where user_id = ?", Long.class, userId)).isZero();
        verify(queue, never()).processAudio(any());
    }

    private UUID insertProject(UUID owner, String name, String status, String error, String createdAt) {
        UUID id = UUID.randomUUID();
        jdbc.update("insert into projects (id, user_id, name, status, model, duration_sec, error_message, created_at) "
                + "values (?, ?, ?, ?, 'htdemucs', ?, ?, ?::timestamptz)",
                id, owner, name, status, "ready".equals(status) ? 193 : null, error, createdAt);
        return id;
    }

    /**
     * Минимальный корректный mp3 нужной длительности: подряд идущие MPEG-1 Layer III кадры
     * (32 кбит/с, 44.1 кГц, моно) по 104 байта. mp3agic для постоянного битрейта считает длительность
     * как «размер / битрейт», то есть 4000 байт на секунду при 32 кбит/с.
     */
    static byte[] mp3(int seconds) {
        int frames = (int) Math.ceil(seconds * 4000.0 / 104);
        ByteArrayOutputStream out = new ByteArrayOutputStream(frames * 104);
        byte[] frame = new byte[104];
        frame[0] = (byte) 0xFF; // frame sync
        frame[1] = (byte) 0xFB; // MPEG-1, Layer III, без CRC
        frame[2] = (byte) 0x10; // 32 кбит/с, 44.1 кГц, без padding
        frame[3] = (byte) 0xC0; // моно
        for (int i = 0; i < frames; i++) {
            out.writeBytes(frame);
        }
        return out.toByteArray();
    }
}
