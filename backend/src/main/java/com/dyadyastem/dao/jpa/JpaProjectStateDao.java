package com.dyadyastem.dao.jpa;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.dyadyastem.dao.ProjectStateDao;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.repository.ProjectStateRepository;

@Repository
class JpaProjectStateDao implements ProjectStateDao {

    private final ProjectStateRepository states;

    JpaProjectStateDao(ProjectStateRepository states) {
        this.states = states;
    }

    @Override
    public ProjectState save(ProjectState state) {
        return states.save(state);
    }

    @Override
    public Optional<ProjectState> findByProjectId(UUID projectId) {
        return states.findById(projectId);
    }
}
