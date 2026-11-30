package com.dyadyastem.web.dto;

import java.util.HashMap;
import java.util.Map;

import com.dyadyastem.domain.StemMix;
import com.dyadyastem.domain.StemType;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record StemMixRequest(
        @NotNull(message = "required") @DecimalMin(value = "0", message = "out_of_range")
        @DecimalMax(value = "1", message = "out_of_range") Double volume,
        @NotNull(message = "required") Boolean muted,
        @NotNull(message = "required") Boolean solo) {

    public static Map<String, StemMix> toDomain(Map<StemType, StemMixRequest> mixes) {
        if (mixes == null) {
            return null;
        }
        Map<String, StemMix> result = new HashMap<>();
        mixes.forEach((stem, mix) -> result.put(stem.code(), new StemMix(mix.volume(), mix.muted(), mix.solo())));
        return result;
    }
}
