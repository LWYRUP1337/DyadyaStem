package com.dyadyastem.dao;

import java.util.List;
import java.util.UUID;

import com.dyadyastem.domain.Track;

/** Дорожки (стемы). Записывает их воркер, бэкенд только читает. */
public interface TrackDao {

    List<Track> findByProjectId(UUID projectId);
}
