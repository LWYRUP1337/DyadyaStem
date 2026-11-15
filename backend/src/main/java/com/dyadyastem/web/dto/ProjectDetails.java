package com.dyadyastem.web.dto;

import java.util.List;
import java.util.UUID;

import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;

public record ProjectDetails(
        UUID id,
        String name,
        String songTitle,
        ProjectStatus status,
        SeparationModel model,
        Integer durationSec,
        List<TrackResponse> tracks) {

    public static ProjectDetails of(Project project, List<TrackResponse> tracks) {
        return new ProjectDetails(project.getId(), project.getName(), project.getSongTitle(), project.getStatus(),
                project.getModel(), project.getDurationSec(), tracks);
    }
}
