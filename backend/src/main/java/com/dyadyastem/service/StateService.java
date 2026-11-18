package com.dyadyastem.service;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.dao.ProjectStateDao;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.web.dto.ProjectStateResponse;

@Service
public class StateService {

    private final ProjectDao projects;
    private final ProjectStateDao states;

    public StateService(ProjectDao projects, ProjectStateDao states) {
        this.projects = projects;
        this.states = states;
    }

    @Transactional(readOnly = true)
    public ProjectStateResponse get(UUID userId, UUID projectId) {
        return ProjectStateResponse.of(findState(userId, projectId));
    }

    private ProjectState findState(UUID userId, UUID projectId) {
        return projects.findByIdAndUserId(projectId, userId)
                .flatMap(project -> states.findByProjectId(project.getId()))
                .orElseThrow(StateService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "not_found");
    }
}
