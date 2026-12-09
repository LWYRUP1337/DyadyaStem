package com.dyadyastem.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.queue.CeleryTaskQueue;
import com.dyadyastem.storage.StorageService;

@Component
public class ProjectQueueListener {

    static final String QUEUE_FAILED = "Не удалось поставить трек в очередь обработки, нажмите «Повторить»";

    private static final Logger log = LoggerFactory.getLogger(ProjectQueueListener.class);

    private final CeleryTaskQueue queue;
    private final StorageService storage;
    private final ProjectDao projects;

    public ProjectQueueListener(CeleryTaskQueue queue, StorageService storage, ProjectDao projects) {
        this.queue = queue;
        this.storage = storage;
        this.projects = projects;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueue(ProjectSubmittedEvent event) {
        send(event.projectId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueue(ProjectRetriedEvent event) {
        send(event.projectId());
    }

    private void send(UUID projectId) {
        try {
            queue.processAudio(projectId);
        } catch (RuntimeException e) {
            log.error("Failed to enqueue process_audio for project {}", projectId, e);
            projects.findById(projectId)
                    .filter(p -> p.getStatus() == ProjectStatus.PROCESSING)
                    .ifPresent(p -> {
                        p.setStatus(ProjectStatus.ERROR);
                        p.setErrorMessage(QUEUE_FAILED);
                        projects.save(p);
                    });
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void cleanUp(ProjectSubmittedEvent event) {
        if (event.sourceKey() == null) {
            return;
        }
        try {
            storage.delete(event.sourceKey());
        } catch (RuntimeException e) {
            log.warn("Failed to delete orphan source {}", event.sourceKey(), e);
        }
    }
}
