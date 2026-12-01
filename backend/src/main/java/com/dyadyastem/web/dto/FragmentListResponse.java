package com.dyadyastem.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.dyadyastem.domain.Fragment;

import io.swagger.v3.oas.annotations.media.Schema;

public record FragmentListResponse(List<Item> fragments) {

    @Schema(name = "FragmentListItem")
    public record Item(UUID id, String name, double loopStart, double loopEnd, double tempoRatio,
            Instant lastPracticedAt) {

        public static Item of(Fragment fragment) {
            return new Item(fragment.getId(), fragment.getName(), fragment.getLoopStart(),
                    fragment.getLoopEnd(), fragment.getTempoRatio(), fragment.getLastPracticedAt());
        }
    }
}
