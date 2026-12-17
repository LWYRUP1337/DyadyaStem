package com.dyadyastem.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
import com.dyadyastem.dao.TrackDao;
import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.domain.Track;
import com.dyadyastem.domain.User;
import com.dyadyastem.storage.StorageService;
import com.dyadyastem.web.dto.ProjectCreatedResponse;
import com.dyadyastem.web.dto.ProjectDetails;
import com.dyadyastem.web.dto.ProjectRenameResponse;
import com.dyadyastem.web.dto.ProjectStatusResponse;
import com.dyadyastem.web.dto.ProjectSummary;
import com.dyadyastem.web.dto.TrackResponse;

@Service
public class ProjectService {

    private static final Logger log = LoggerFactory.getLogger(ProjectService.class);
    private static final List<String> MEDIA_EXTENSIONS = List.of(".wav", ".flac", ".m4a", ".ogg", ".mp4");
    private static final List<String> MEDIA_PAGE_HOSTS =
            List.of("youtube.com", "youtu.be", "youtube-nocookie.com", "spotify.com", "spotify.link", "spoti.fi");

    private final ProjectDao projects;
    private final ProjectStateDao states;
    private final TrackDao tracks;
    private final UserDao users;
    private final StorageService storage;
    private final Mp3Inspector mp3;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;
    private final AppProperties.Limits limits;

    public ProjectService(ProjectDao projects, ProjectStateDao states, TrackDao tracks, UserDao users,
            StorageService storage, Mp3Inspector mp3, ApplicationEventPublisher events, TransactionTemplate tx,
            AppProperties properties) {
        this.projects = projects;
        this.states = states;
        this.tracks = tracks;
        this.users = users;
        this.storage = storage;
        this.mp3 = mp3;
        this.events = events;
        this.tx = tx;
        this.limits = properties.limits();
    }

    public ProjectCreatedResponse create(UUID userId, String name, String songTitle, SeparationModel model,
            MultipartFile file, String sourceUrl) {
        if ((file == null) == (sourceUrl == null)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "exactly_one_source_required");
        }
        if (file == null) {
            return createFromUrl(userId, name, songTitle, model, validatedSourceUrl(sourceUrl));
        }
        String filename = file.getOriginalFilename();
        boolean additionalFormat = filename != null
                && MEDIA_EXTENSIONS.stream().anyMatch(filename.toLowerCase(Locale.ROOT)::endsWith);
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, additionalFormat ? "invalid_media" : "invalid_mp3");
        }
        if (file.getSize() > limits.maxUploadMb() * 1024L * 1024L) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "file_too_large");
        }
        Path temp = null;
        try {
            temp = Files.createTempFile("upload-", additionalFormat ? ".media" : ".mp3");
            file.transferTo(temp);
            if (!additionalFormat) {
                mp3.check(temp);
            }
            Path source = temp;
            String fileHash = sha256(source);
            return tx.execute(status -> createInTransaction(
                    userId, name.strip(), blankToNull(songTitle), model, source, fileHash, additionalFormat));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            deleteQuietly(temp);
        }
    }

    private ProjectCreatedResponse createFromUrl(UUID userId, String name, String songTitle, SeparationModel model,
            String sourceUrl) {
        return tx.execute(status -> {
            User user = lockUser(userId);
            checkProcessingLimit(userId);
            Project project = new Project(user, name.strip(), blankToNull(songTitle), model);
            project.setSourceUrl(sourceUrl);
            savePendingProject(project);
            events.publishEvent(new ProjectSubmittedEvent(project.getId(), null));
            return new ProjectCreatedResponse(project.getId(), project.getStatus());
        });
    }

    private static String validatedSourceUrl(String sourceUrl) {
        URI uri;
        try {
            uri = new URI(sourceUrl);
        } catch (URISyntaxException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "source_url: invalid_value");
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "source_url: invalid_value");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT).replaceFirst("\\.$", "");
        if (MEDIA_PAGE_HOSTS.stream().anyMatch(domain -> host.equals(domain) || host.endsWith("." + domain))) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "unsupported_media_source");
        }
        return sourceUrl;
    }

    private ProjectCreatedResponse createInTransaction(UUID userId, String name, String songTitle,
            SeparationModel model, Path source, String fileHash, boolean additionalFormat) {
        User user = lockUser(userId);
        rejectDuplicate(userId, fileHash, model);
        checkProcessingLimit(userId);

        Project project = savePendingProject(new Project(user, name, songTitle, model, fileHash));

        String key = additionalFormat ? StorageService.mediaSourceKey(project.getId()) : StorageService.sourceKey(project.getId());
        events.publishEvent(new ProjectSubmittedEvent(project.getId(), key));
        try (InputStream content = Files.newInputStream(source)) {
            if (additionalFormat) {
                storage.putMedia(key, content, Files.size(source));
            } else {
                storage.putMp3(key, content, Files.size(source));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        project.setSourceFileKey(key);
        projects.save(project);

        return new ProjectCreatedResponse(project.getId(), project.getStatus());
    }

    private Project savePendingProject(Project project) {
        Project saved = projects.save(project);
        states.save(new ProjectState(saved));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ProjectSummary> list(UUID userId) {
        return projects.findByUserIdNewestFirst(userId).stream().map(ProjectSummary::of).toList();
    }

    @Transactional(readOnly = true)
    public ProjectDetails get(UUID userId, UUID projectId) {
        Project project = findOwned(userId, projectId);
        List<TrackResponse> trackList = project.getStatus() == ProjectStatus.READY
                ? tracks.findByProjectId(project.getId()).stream()
                        .sorted(Comparator.comparing(Track::getStemType))
                        .map(this::toResponse)
                        .toList()
                : List.of();
        return ProjectDetails.of(project, trackList);
    }

    @Transactional
    public ProjectRenameResponse rename(UUID userId, UUID projectId, String name) {
        Project project = findOwned(userId, projectId);
        project.setName(name.strip());
        return new ProjectRenameResponse(project.getId(), project.getName());
    }

    @Transactional(readOnly = true)
    public ProjectStatusResponse status(UUID userId, UUID projectId) {
        return ProjectStatusResponse.of(findOwned(userId, projectId));
    }

    @Transactional
    public ProjectCreatedResponse retry(UUID userId, UUID projectId) {
        lockUser(userId);
        Project project = findOwned(userId, projectId);
        if (project.getStatus() != ProjectStatus.ERROR) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "not_in_error");
        }
        checkProcessingLimit(userId);
        project.setStatus(ProjectStatus.PROCESSING);
        project.setErrorMessage(null);
        projects.save(project);
        events.publishEvent(new ProjectRetriedEvent(project.getId()));
        return new ProjectCreatedResponse(project.getId(), project.getStatus());
    }

    public void delete(UUID userId, UUID projectId) {
        String sourceKey = tx.execute(status -> {
            Project project = findOwned(userId, projectId);
            projects.deleteById(project.getId());
            return project.getSourceFileKey();
        });
        try {
            storage.delete(sourceKey != null ? sourceKey : StorageService.sourceKey(projectId));
        } catch (RuntimeException e) {
            log.warn("Failed to delete source of project {}", projectId, e);
        }
        try {
            storage.deletePrefix(StorageService.stemsPrefix(projectId));
        } catch (RuntimeException e) {
            log.warn("Failed to delete stems of project {}", projectId, e);
        }
    }

    private TrackResponse toResponse(Track track) {
        return new TrackResponse(track.getId(), track.getStemType(), storage.presignGet(track.getFileKey()).toString());
    }

    private User lockUser(UUID userId) {
        return users.lockById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "unauthorized"));
    }

    private void checkProcessingLimit(UUID userId) {
        if (projects.countByUserIdAndStatus(userId, ProjectStatus.PROCESSING) >= limits.maxProcessingProjects()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "too_many_processing");
        }
    }

    private Project findOwned(UUID userId, UUID projectId) {
        return projects.findByIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "not_found"));
    }

    private void rejectDuplicate(UUID userId, String fileHash, SeparationModel model) {
        projects.findByUserIdAndFileHashAndModel(userId, fileHash, model).ifPresent(existing -> {
            throw new DuplicateProjectException(existing);
        });
    }

    private static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
        try (DigestInputStream input = new DigestInputStream(Files.newInputStream(file), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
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
        }
    }
}
