package com.dyadyastem.dao;

import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.ProjectState;

public interface ProjectStateDao {

    ProjectState save(ProjectState state);

    Optional<ProjectState> findByProjectId(UUID projectId);
}
