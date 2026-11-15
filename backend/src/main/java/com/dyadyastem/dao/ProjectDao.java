package com.dyadyastem.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;

public interface ProjectDao {

    Project save(Project project);

    Optional<Project> findById(UUID id);

    Optional<Project> findByIdAndUserId(UUID id, UUID userId);

    List<Project> findByUserIdNewestFirst(UUID userId);

    long countByUserIdAndStatus(UUID userId, ProjectStatus status);

    void deleteById(UUID id);
}
