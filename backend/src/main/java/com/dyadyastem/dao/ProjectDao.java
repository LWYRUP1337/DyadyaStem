package com.dyadyastem.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;

/** Проекты пользователей. */
public interface ProjectDao {

    /** Сохраняет новый проект (после вызова у него есть id) или изменения существующего. */
    Project save(Project project);

    Optional<Project> findById(UUID id);

    /** Проект, только если он принадлежит пользователю: чужой и несуществующий для API одинаково «не найден». */
    Optional<Project> findByIdAndUserId(UUID id, UUID userId);

    /** Все проекты пользователя, свежие сверху. */
    List<Project> findByUserIdNewestFirst(UUID userId);

    long countByUserIdAndStatus(UUID userId, ProjectStatus status);
}
