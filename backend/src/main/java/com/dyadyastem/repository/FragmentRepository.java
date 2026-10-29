package com.dyadyastem.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dyadyastem.domain.Fragment;

public interface FragmentRepository extends JpaRepository<Fragment, UUID> {

    List<Fragment> findByProjectIdOrderByLastPracticedAtDesc(UUID projectId);

    Optional<Fragment> findByIdAndProjectId(UUID id, UUID projectId);
}
