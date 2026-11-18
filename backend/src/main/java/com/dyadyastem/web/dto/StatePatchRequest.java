package com.dyadyastem.web.dto;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.SpeedRampConfig;
import com.dyadyastem.domain.StemMix;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;

public class StatePatchRequest {

    private Optional<UUID> activeFragmentId;
    private Optional<@DecimalMin(value = "0", message = "out_of_range")
            @DecimalMax(value = "1", message = "out_of_range") Double> masterVolume;
    private Optional<@Positive(message = "out_of_range") Double> tempoRatio;
    private Optional<Map<String, StemMix>> stemVolumes;
    private Optional<Double> loopStart;
    private Optional<Double> loopEnd;
    private Optional<@Valid SpeedRampConfig> speedRampConfig;

    public Optional<UUID> getActiveFragmentId() {
        return activeFragmentId;
    }

    public Optional<Double> getMasterVolume() {
        return masterVolume;
    }

    public Optional<Double> getTempoRatio() {
        return tempoRatio;
    }

    public Optional<Map<String, StemMix>> getStemVolumes() {
        return stemVolumes;
    }

    public Optional<Double> getLoopStart() {
        return loopStart;
    }

    public Optional<Double> getLoopEnd() {
        return loopEnd;
    }

    public Optional<SpeedRampConfig> getSpeedRampConfig() {
        return speedRampConfig;
    }
}
