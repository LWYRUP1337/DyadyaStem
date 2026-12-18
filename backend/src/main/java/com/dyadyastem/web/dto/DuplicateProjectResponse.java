package com.dyadyastem.web.dto;

import java.util.UUID;

import com.dyadyastem.domain.ProjectStatus;

public record DuplicateProjectResponse(String detail, UUID id, ProjectStatus status) {
}
