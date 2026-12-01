package com.dyadyastem.web.dto;

import java.time.Instant;
import java.util.UUID;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;

/** Карточка проекта на дашборде ({@code GET /projects}). */
public record ProjectSummary(
        UUID id,
        String name,
        ProjectStatus status,
        SeparationModel model,
        Integer durationSec,
        String errorMessage,
        Instant createdAt) {

    /** По контракту {@code error_message} заполнен только у проектов в статусе {@code error}. */
    public static ProjectSummary of(Project project) {
        String error = project.getStatus() == ProjectStatus.ERROR ? project.getErrorMessage() : null;
        return new ProjectSummary(project.getId(), project.getName(), project.getStatus(), project.getModel(),
                project.getDurationSec(), error, project.getCreatedAt());
    }
}
