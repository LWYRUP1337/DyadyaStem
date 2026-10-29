package com.dyadyastem.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dyadyastem.domain.Track;

public interface TrackRepository extends JpaRepository<Track, UUID> {

    List<Track> findByProjectId(UUID projectId);
}
