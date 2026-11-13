package com.dyadyastem.dao;

import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.ProjectState;

/** Черновик состояния workspace (одна запись на проект). */
public interface ProjectStateDao {

    ProjectState save(ProjectState state);

    Optional<ProjectState> findByProjectId(UUID projectId);
}
