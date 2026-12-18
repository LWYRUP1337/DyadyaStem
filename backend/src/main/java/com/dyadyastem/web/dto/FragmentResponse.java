package com.dyadyastem.web.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.SpeedRampConfig;
import com.dyadyastem.domain.StemMix;

public record FragmentResponse(
        UUID id, UUID projectId, String name, double loopStart, double loopEnd, double masterVolume,
        double tempoRatio, double bestTempoRatio, int practiceCount, Map<String, StemMix> stemVolumes,
        SpeedRampConfig speedRampConfig, Instant lastPracticedAt, Instant createdAt) {

    public static FragmentResponse of(Fragment fragment) {
        return new FragmentResponse(fragment.getId(), fragment.getProject().getId(), fragment.getName(),
                fragment.getLoopStart(), fragment.getLoopEnd(), fragment.getMasterVolume(), fragment.getTempoRatio(),
                fragment.getBestTempoRatio(), fragment.getPracticeCount(), fragment.getStemVolumes(),
                fragment.getSpeedRampConfig(), fragment.getLastPracticedAt(), fragment.getCreatedAt());
    }
}
