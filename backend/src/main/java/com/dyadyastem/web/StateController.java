package com.dyadyastem.web;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.StateService;
import com.dyadyastem.web.dto.ProjectStateResponse;
import com.dyadyastem.web.dto.StatePatchRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "state")
@RestController
@RequestMapping("/projects/{id}/state")
public class StateController {

    private final StateService state;

    public StateController(StateService state) {
        this.state = state;
    }

    @Operation(operationId = "get")
    @GetMapping
    public ProjectStateResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return state.get(TokenService.userId(jwt), id);
    }

    @PatchMapping
    public ProjectStateResponse patch(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody StatePatchRequest request) {
        return state.patch(TokenService.userId(jwt), id, request);
    }
}
