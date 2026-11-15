package com.dyadyastem.web.dto;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ProjectStatusResponse(ProjectStatus status, String errorMessage) {

    public static ProjectStatusResponse of(Project project) {
        String error = project.getStatus() == ProjectStatus.ERROR ? project.getErrorMessage() : null;
        return new ProjectStatusResponse(project.getStatus(), error);
    }
}
