package com.dyadyastem.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    List<Project> findByUserIdOrderByCreatedAtDesc(UUID userId);

    Optional<Project> findByIdAndUserId(UUID id, UUID userId);

    Optional<Project> findByUserIdAndFileHashAndModel(UUID userId, String fileHash, SeparationModel model);

    long countByUserIdAndStatus(UUID userId, ProjectStatus status);
}
