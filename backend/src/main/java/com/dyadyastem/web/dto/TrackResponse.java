package com.dyadyastem.web.dto;

import java.util.UUID;

import com.dyadyastem.domain.StemType;

public record TrackResponse(UUID id, StemType stemType, String url) {
}
