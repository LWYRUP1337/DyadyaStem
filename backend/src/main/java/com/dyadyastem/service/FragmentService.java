package com.dyadyastem.service;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.dao.FragmentDao;
import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.Project;
import com.dyadyastem.web.dto.FragmentCreateRequest;
import com.dyadyastem.web.dto.FragmentListResponse;
import com.dyadyastem.web.dto.FragmentResponse;
import com.dyadyastem.web.dto.StemMixRequest;

@Service
public class FragmentService {

    private final ProjectDao projects;
    private final FragmentDao fragments;

    public FragmentService(ProjectDao projects, FragmentDao fragments) {
        this.projects = projects;
        this.fragments = fragments;
    }

    @Transactional(readOnly = true)
    public FragmentListResponse list(UUID userId, UUID projectId) {
        findProject(userId, projectId);
        return new FragmentListResponse(fragments.findByProjectIdRecentFirst(projectId).stream()
                .map(FragmentListResponse.Item::of)
                .toList());
    }

    @Transactional
    public FragmentResponse create(UUID userId, UUID projectId, FragmentCreateRequest request) {
        Project project = findProject(userId, projectId);
        StateService.checkLoop(request.loopStart(), request.loopEnd());
        if (!Double.isFinite(request.tempoRatio())) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "tempo_ratio: out_of_range");
        }
        Fragment fragment = new Fragment(project, request.name(), request.loopStart(), request.loopEnd(),
                request.masterVolume(), request.tempoRatio(), StemMixRequest.toDomain(request.stemVolumes()), request.speedRampConfig());
        return FragmentResponse.of(fragments.save(fragment));
    }

    @Transactional(readOnly = true)
    public FragmentResponse get(UUID userId, UUID projectId, UUID fragmentId) {
        return FragmentResponse.of(findFragment(userId, projectId, fragmentId));
    }

    @Transactional
    public FragmentResponse rename(UUID userId, UUID projectId, UUID fragmentId, String name) {
        Fragment fragment = findFragment(userId, projectId, fragmentId);
        fragment.setName(name);
        return FragmentResponse.of(fragments.save(fragment));
    }

    @Transactional
    public void delete(UUID userId, UUID projectId, UUID fragmentId) {
        fragments.deleteById(findFragment(userId, projectId, fragmentId).getId());
    }

    private Fragment findFragment(UUID userId, UUID projectId, UUID fragmentId) {
        findProject(userId, projectId);
        return fragments.findByIdAndProjectId(fragmentId, projectId)
                .orElseThrow(FragmentService::notFound);
    }

    private Project findProject(UUID userId, UUID projectId) {
        return projects.findByIdAndUserId(projectId, userId).orElseThrow(FragmentService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "not_found");
    }
}
