package com.dyadyastem.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.ProjectService;
import com.dyadyastem.web.dto.DuplicateProjectResponse;
import com.dyadyastem.web.dto.ProjectCreatedResponse;
import com.dyadyastem.web.dto.ProjectDetails;
import com.dyadyastem.web.dto.ProjectListResponse;
import com.dyadyastem.web.dto.ProjectRenameRequest;
import com.dyadyastem.web.dto.ProjectRenameResponse;
import com.dyadyastem.web.dto.ProjectStatusResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Проекты (контракт, раздел «Проекты»). Пользователь всегда берётся из токена, поэтому чужие проекты не видны. */
@Tag(name = "projects")
@RestController
@RequestMapping("/projects")
public class ProjectController {

    private final ProjectService projects;

    public ProjectController(ProjectService projects) {
        this.projects = projects;
    }

    @GetMapping
    public ProjectListResponse list(@AuthenticationPrincipal Jwt jwt) {
        return new ProjectListResponse(projects.list(TokenService.userId(jwt)));
    }

    @ApiResponse(responseCode = "202", description = "Accepted", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "409", description = "duplicate_project or too_many_processing",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = DuplicateProjectResponse.class)))
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ProjectCreatedResponse create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("name") @NotBlank(message = "required") @Size(max = 100, message = "too_long") String name,
            @RequestParam("model") SeparationModel model,
            @RequestParam(value = "song_title", required = false) @Size(max = 100, message = "too_long") String songTitle,
            @RequestParam(value = "source_url", required = false) @Size(max = 2048, message = "too_long") String sourceUrl,
            @RequestPart(value = "file", required = false) MultipartFile file) {
        return projects.create(TokenService.userId(jwt), name, songTitle, model, file, sourceUrl);
    }

    @Operation(operationId = "get_1")
    @GetMapping("/{id}")
    public ProjectDetails get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return projects.get(TokenService.userId(jwt), id);
    }

    @PatchMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    public ProjectRenameResponse rename(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody ProjectRenameRequest request) {
        return projects.rename(TokenService.userId(jwt), id, request.name());
    }

    @GetMapping("/{id}/status")
    public ProjectStatusResponse status(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return projects.status(TokenService.userId(jwt), id);
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ProjectCreatedResponse retry(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return projects.retry(TokenService.userId(jwt), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        projects.delete(TokenService.userId(jwt), id);
    }
}
