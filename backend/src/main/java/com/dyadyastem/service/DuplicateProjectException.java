package com.dyadyastem.service;

import java.util.UUID;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;

public class DuplicateProjectException extends RuntimeException {

    private final UUID projectId;
    private final ProjectStatus status;

    public DuplicateProjectException(Project project) {
        super("duplicate_project");
        this.projectId = project.getId();
        this.status = project.getStatus();
    }

    public UUID getProjectId() {
        return projectId;
    }

    public ProjectStatus getStatus() {
        return status;
    }
}
