package com.dyadyastem.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record SpeedRampConfig(
        @JsonProperty("repeats_to_speedup") @Min(value = 1, message = "out_of_range") @Max(value = 10, message = "out_of_range") int repeatsToSpeedup,
        @JsonProperty("step_percent") @Min(value = 2, message = "out_of_range") @Max(value = 25, message = "out_of_range") int stepPercent,
        @JsonProperty("max_percent") @Min(value = 100, message = "out_of_range") @Max(value = 150, message = "out_of_range") int maxPercent) {
}
