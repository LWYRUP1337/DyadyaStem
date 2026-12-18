package com.dyadyastem.dao.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.repository.ProjectRepository;

@Repository
class JpaProjectDao implements ProjectDao {

    private final ProjectRepository projects;

    JpaProjectDao(ProjectRepository projects) {
        this.projects = projects;
    }

    @Override
    public Project save(Project project) {
        return projects.save(project);
    }

    @Override
    public Optional<Project> findById(UUID id) {
        return projects.findById(id);
    }

    @Override
    public Optional<Project> findByIdAndUserId(UUID id, UUID userId) {
        return projects.findByIdAndUserId(id, userId);
    }

    @Override
    public List<Project> findByUserIdNewestFirst(UUID userId) {
        return projects.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Override
    public Optional<Project> findByUserIdAndFileHashAndModel(UUID userId, String fileHash, SeparationModel model) {
        return projects.findByUserIdAndFileHashAndModel(userId, fileHash, model);
    }

    @Override
    public long countByUserIdAndStatus(UUID userId, ProjectStatus status) {
        return projects.countByUserIdAndStatus(userId, status);
    }

    @Override
    public void deleteById(UUID id) {
        projects.deleteById(id);
    }
}
