package com.dyadyastem.dao.jpa;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.dyadyastem.dao.TrackDao;
import com.dyadyastem.domain.Track;
import com.dyadyastem.repository.TrackRepository;

@Repository
class JpaTrackDao implements TrackDao {

    private final TrackRepository tracks;

    JpaTrackDao(TrackRepository tracks) {
        this.tracks = tracks;
    }

    @Override
    public List<Track> findByProjectId(UUID projectId) {
        return tracks.findByProjectId(projectId);
    }
}
