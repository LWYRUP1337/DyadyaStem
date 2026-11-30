package com.dyadyastem.web.dto;

import java.util.Map;

import com.dyadyastem.domain.SpeedRampConfig;
import com.dyadyastem.domain.StemType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record FragmentCreateRequest(
        @NotBlank(message = "required") @Size(max = 50, message = "too_long") String name,
        @NotNull(message = "required") Double loopStart,
        @NotNull(message = "required") Double loopEnd,
        @NotNull(message = "required") @DecimalMin(value = "0", message = "out_of_range")
        @DecimalMax(value = "1", message = "out_of_range") Double masterVolume,
        @NotNull(message = "required") @Positive(message = "out_of_range") Double tempoRatio,
        Map<StemType, @Valid @NotNull(message = "required") StemMixRequest> stemVolumes,
        @Valid SpeedRampConfig speedRampConfig) {
}
