package com.dyadyastem.service;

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

/**
 * Что делать после транзакции создания проекта (ТЗ 1.4: задача ставится только после коммита).
 * Если поставить задачу раньше, воркер может прочитать БД до коммита и не найти проект.
 */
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

    /**
     * Коммит прошёл — отдаём задачу воркеру. Если Redis недоступен, проект иначе навсегда застрял бы
     * в {@code processing} и занимал место в лимите, поэтому переводим его в {@code error} с понятной причиной.
     * Транзакция создания уже закрыта, для этой записи нужна новая ({@code REQUIRES_NEW}).
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enqueue(ProjectSubmittedEvent event) {
        try {
            queue.processAudio(event.projectId());
        } catch (RuntimeException e) {
            log.error("Failed to enqueue process_audio for project {}", event.projectId(), e);
            projects.findById(event.projectId())
                    .filter(p -> p.getStatus() == ProjectStatus.PROCESSING)
                    .ifPresent(p -> {
                        p.setStatus(ProjectStatus.ERROR);
                        p.setErrorMessage(QUEUE_FAILED);
                        projects.save(p);
                    });
        }
    }

    /** Транзакция откатилась после загрузки файла — убираем исходник, чтобы в бакете не копился мусор. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void cleanUp(ProjectSubmittedEvent event) {
        try {
            storage.delete(event.sourceKey());
        } catch (RuntimeException e) {
            log.warn("Failed to delete orphan source {}", event.sourceKey(), e);
        }
    }
}
