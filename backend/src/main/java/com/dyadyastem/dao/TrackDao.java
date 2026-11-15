package com.dyadyastem.dao;

import java.util.List;
import java.util.UUID;

import com.dyadyastem.domain.Track;

public interface TrackDao {

    List<Track> findByProjectId(UUID projectId);
}
