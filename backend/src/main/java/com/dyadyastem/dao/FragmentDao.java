package com.dyadyastem.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.Fragment;

public interface FragmentDao {

    Fragment save(Fragment fragment);

    Optional<Fragment> findByIdAndProjectId(UUID id, UUID projectId);

    List<Fragment> findByProjectIdRecentFirst(UUID projectId);

    List<Fragment> findByUserIdRecentFirst(UUID userId);

    void deleteById(UUID id);
}
