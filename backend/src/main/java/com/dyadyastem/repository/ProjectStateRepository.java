package com.dyadyastem.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dyadyastem.domain.ProjectState;

public interface ProjectStateRepository extends JpaRepository<ProjectState, UUID> {
}
