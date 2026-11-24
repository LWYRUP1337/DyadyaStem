package com.dyadyastem.web;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dyadyastem.security.TokenService;
import com.dyadyastem.service.FragmentService;
import com.dyadyastem.web.dto.FragmentCreateRequest;
import com.dyadyastem.web.dto.FragmentListResponse;
import com.dyadyastem.web.dto.FragmentRenameRequest;
import com.dyadyastem.web.dto.FragmentResponse;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "fragments")
@RestController
@RequestMapping("/projects/{id}/fragments")
public class FragmentController {

    private final FragmentService fragments;

    public FragmentController(FragmentService fragments) {
        this.fragments = fragments;
    }

    @GetMapping
    public FragmentListResponse listFragments(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return fragments.list(TokenService.userId(jwt), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FragmentResponse createFragment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @Valid @RequestBody FragmentCreateRequest request) {
        return fragments.create(TokenService.userId(jwt), id, request);
    }

    @GetMapping("/{fragment_id}")
    public FragmentResponse getFragment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @PathVariable("fragment_id") UUID fragmentId) {
        return fragments.get(TokenService.userId(jwt), id, fragmentId);
    }

    @PatchMapping("/{fragment_id}")
    public FragmentResponse renameFragment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @PathVariable("fragment_id") UUID fragmentId, @Valid @RequestBody FragmentRenameRequest request) {
        return fragments.rename(TokenService.userId(jwt), id, fragmentId, request.name());
    }

    @DeleteMapping("/{fragment_id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFragment(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id,
            @PathVariable("fragment_id") UUID fragmentId) {
        fragments.delete(TokenService.userId(jwt), id, fragmentId);
    }
}
