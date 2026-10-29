package com.dyadyastem.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SpeedRampConfig(
        @JsonProperty("repeats_to_speedup") @Min(1) @Max(10) int repeatsToSpeedup,
        @JsonProperty("step_percent") @Min(2) @Max(25) int stepPercent,
        @JsonProperty("max_percent") @Min(100) @Max(150) int maxPercent) {
}
