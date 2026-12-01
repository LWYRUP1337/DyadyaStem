package com.dyadyastem.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.dyadyastem.dao.FragmentDao;
import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.dao.ProjectStateDao;
import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.web.dto.ProjectStateResponse;
import com.dyadyastem.web.dto.StatePatchRequest;
import com.dyadyastem.web.dto.StemMixRequest;

@Service
public class StateService {

    private static final double MIN_LOOP_SEC = 1.0;

    private final ProjectDao projects;
    private final ProjectStateDao states;
    private final FragmentDao fragments;

    public StateService(ProjectDao projects, ProjectStateDao states, FragmentDao fragments) {
        this.projects = projects;
        this.states = states;
        this.fragments = fragments;
    }

    @Transactional(readOnly = true)
    public ProjectStateResponse get(UUID userId, UUID projectId) {
        return ProjectStateResponse.of(findState(userId, projectId));
    }

    @Transactional
    public ProjectStateResponse patch(UUID userId, UUID projectId, StatePatchRequest request) {
        if (request.getActiveFragmentId() == null) {
            throw unprocessable("active_fragment_id: required");
        }
        ProjectState state = findState(userId, projectId);
        Fragment fragment = request.getActiveFragmentId()
                .map(id -> fragments.findByIdAndProjectId(id, projectId).orElseThrow(StateService::notFound))
                .orElse(null);

        if (isContextSwitch(request)) {
            openFragment(fragment);
            state.setActiveFragment(fragment);
        } else if (fragment == null) {
            writeDraft(state, request);
        } else {
            writeFragment(fragment, request);
        }
        states.save(state);
        return ProjectStateResponse.of(state);
    }

    private void openFragment(Fragment fragment) {
        if (fragment != null) {
            fragment.open();
            fragments.save(fragment);
        }
    }

    private void writeDraft(ProjectState state, StatePatchRequest request) {
        Double loopStart = merge(request.getLoopStart(), state.getLoopStart());
        Double loopEnd = merge(request.getLoopEnd(), state.getLoopEnd());
        if (loopStart != null || loopEnd != null) {
            checkLoop(loopStart, loopEnd);
        }
        state.setMasterVolume(required(merge(request.getMasterVolume(), state.getMasterVolume()), "master_volume"));
        state.setTempoRatio(checkTempo(merge(request.getTempoRatio(), state.getTempoRatio())));
        if (request.getStemVolumes() != null) {
            state.setStemVolumes(StemMixRequest.toDomain(request.getStemVolumes().orElse(null)));
        }
        state.setLoopStart(loopStart);
        state.setLoopEnd(loopEnd);
        state.setSpeedRampConfig(merge(request.getSpeedRampConfig(), state.getSpeedRampConfig()));
    }

    private void writeFragment(Fragment fragment, StatePatchRequest request) {
        Double loopStart = merge(request.getLoopStart(), fragment.getLoopStart());
        Double loopEnd = merge(request.getLoopEnd(), fragment.getLoopEnd());
        checkLoop(loopStart, loopEnd);
        fragment.setMasterVolume(required(merge(request.getMasterVolume(), fragment.getMasterVolume()), "master_volume"));
        fragment.setTempoRatio(checkTempo(merge(request.getTempoRatio(), fragment.getTempoRatio())));
        if (request.getStemVolumes() != null) {
            fragment.setStemVolumes(StemMixRequest.toDomain(request.getStemVolumes().orElse(null)));
        }
        fragment.setLoopStart(loopStart);
        fragment.setLoopEnd(loopEnd);
        fragment.setSpeedRampConfig(merge(request.getSpeedRampConfig(), fragment.getSpeedRampConfig()));
        fragment.touch();
        fragments.save(fragment);
    }

    private static double checkTempo(Double tempo) {
        double value = required(tempo, "tempo_ratio");
        if (!Double.isFinite(value) || value <= 0) {
            throw unprocessable("tempo_ratio: out_of_range");
        }
        return value;
    }

    static void checkLoop(Double loopStart, Double loopEnd) {
        required(loopStart, "loop_start");
        required(loopEnd, "loop_end");
        if (!Double.isFinite(loopStart) || loopStart < 0) {
            throw unprocessable("loop_start: out_of_range");
        }
        if (!Double.isFinite(loopEnd)) {
            throw unprocessable("loop_end: out_of_range");
        }
        if (loopEnd - loopStart < MIN_LOOP_SEC) {
            throw unprocessable("loop_end: loop_too_short");
        }
    }

    private static boolean isContextSwitch(StatePatchRequest request) {
        return request.getMasterVolume() == null
                && request.getTempoRatio() == null
                && request.getStemVolumes() == null
                && request.getLoopStart() == null
                && request.getLoopEnd() == null
                && request.getSpeedRampConfig() == null;
    }

    private static <T> T merge(Optional<T> field, T current) {
        return field == null ? current : field.orElse(null);
    }

    private static <T> T required(T value, String field) {
        if (value == null) {
            throw unprocessable(field + ": required");
        }
        return value;
    }

    private ProjectState findState(UUID userId, UUID projectId) {
        return projects.findByIdAndUserId(projectId, userId)
                .flatMap(project -> states.findByProjectId(project.getId()))
                .orElseThrow(StateService::notFound);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "not_found");
    }

    private static ResponseStatusException unprocessable(String detail) {
        return new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, detail);
    }
}
