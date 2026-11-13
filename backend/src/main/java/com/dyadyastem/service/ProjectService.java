package com.dyadyastem.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.config.AppProperties;
import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.dao.ProjectStateDao;
import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.domain.User;
import com.dyadyastem.storage.StorageService;
import com.dyadyastem.web.dto.ProjectCreatedResponse;
import com.dyadyastem.web.dto.ProjectSummary;

/** Создание проекта из mp3 и список проектов (БЭК-2.2). */
@Service
public class ProjectService {

    private final ProjectDao projects;
    private final ProjectStateDao states;
    private final UserDao users;
    private final StorageService storage;
    private final Mp3Inspector mp3;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final AppProperties.Limits limits;

    public ProjectService(ProjectDao projects, ProjectStateDao states, UserDao users,
            StorageService storage, Mp3Inspector mp3, ApplicationEventPublisher events, TransactionTemplate tx,
            AppProperties properties) {
        this.projects = projects;
        this.states = states;
        this.users = users;
        this.storage = storage;
        this.mp3 = mp3;
        this.events = events;
        this.tx = tx;
        this.limits = properties.limits();
    }

    public ProjectCreatedResponse create(UUID userId, String name, String songTitle, SeparationModel model,
            MultipartFile file) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid_mp3");
        }
        // основной лимит размера — spring.servlet.multipart.max-file-size; здесь страховка на случай его смены
        if (file.getSize() > limits.maxUploadMb() * 1024L * 1024L) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "file_too_large");
        }
        Path temp = null;
        try {
            // mp3agic читает файл с диска, поэтому сначала копируем загрузку во временный файл
            temp = Files.createTempFile("upload-", ".mp3");
            file.transferTo(temp);
            // проверка до транзакции: разбор файла не должен держать блокировку пользователя
            mp3.check(temp);
            Path source = temp;
            return tx.execute(status -> createInTransaction(userId, name.strip(), blankToNull(songTitle), model, source));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            deleteQuietly(temp);
        }
    }

    /**
     * Одна транзакция: проверка лимита, {@code Project} + {@code ProjectState}, загрузка исходника в Garage.
     * Задачу воркеру ставит {@link ProjectQueueListener} уже после коммита.
     */
    private ProjectCreatedResponse createInTransaction(UUID userId, String name, String songTitle,
            SeparationModel model, Path source) {
        User user = users.lockById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "unauthorized"));
        if (projects.countByUserIdAndStatus(userId, ProjectStatus.PROCESSING) >= limits.maxProcessingProjects()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "too_many_processing");
        }

        // id генерируется при save, он нужен для ключа файла sources/{project_id}.mp3
        Project project = projects.save(new Project(user, name, songTitle, model));
        states.save(new ProjectState(project));

        String key = StorageService.sourceKey(project.getId());
        try (InputStream content = Files.newInputStream(source)) {
            storage.putMp3(key, content, Files.size(source));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        project.setSourceFileKey(key);
        // явное сохранение: по контракту DAO изменения записываются только через save
        projects.save(project);

        events.publishEvent(new ProjectSubmittedEvent(project.getId(), key));
        return new ProjectCreatedResponse(project.getId(), project.getStatus());
    }

    /** Проекты пользователя, свежие сверху (дашборд, ФТ-8). Поиск — на клиенте. */
    @Transactional(readOnly = true)
    public List<ProjectSummary> list(UUID userId) {
        return projects.findByUserIdNewestFirst(userId).stream().map(ProjectSummary::of).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static void deleteQuietly(Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // временный файл всё равно в tmp; ошибка удаления не должна ломать ответ
        }
    }
}
