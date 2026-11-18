package com.dyadyastem.web.dto;

import java.util.Map;
import java.util.UUID;

import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.domain.SpeedRampConfig;
import com.dyadyastem.domain.StemMix;

public record ProjectStateResponse(
        UUID activeFragmentId,
        double masterVolume,
        double tempoRatio,
        Map<String, StemMix> stemVolumes,
        Double loopStart,
        Double loopEnd,
        SpeedRampConfig speedRampConfig) {

    public static ProjectStateResponse of(ProjectState state) {
        Fragment fragment = state.getActiveFragment();
        if (fragment == null) {
            return new ProjectStateResponse(null, state.getMasterVolume(), state.getTempoRatio(),
                    state.getStemVolumes(), state.getLoopStart(), state.getLoopEnd(), state.getSpeedRampConfig());
        }
        return new ProjectStateResponse(fragment.getId(), fragment.getMasterVolume(), fragment.getTempoRatio(),
                fragment.getStemVolumes(), fragment.getLoopStart(), fragment.getLoopEnd(),
                fragment.getSpeedRampConfig());
    }
}
