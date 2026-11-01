package com.dyadyastem.web.dto;

import java.util.UUID;

import com.dyadyastem.domain.ProjectStatus;

/** Ответ {@code 202} на {@code POST /projects}: {@code { "id": "...", "status": "processing" }}. */
public record ProjectCreatedResponse(UUID id, ProjectStatus status) {
}
