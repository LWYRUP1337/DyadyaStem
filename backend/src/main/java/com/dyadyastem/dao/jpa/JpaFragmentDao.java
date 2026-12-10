package com.dyadyastem.dao.jpa;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Repository;

import com.dyadyastem.dao.FragmentDao;
import com.dyadyastem.domain.Fragment;
import com.dyadyastem.repository.FragmentRepository;

@Repository
class JpaFragmentDao implements FragmentDao {

    private final FragmentRepository fragments;

    JpaFragmentDao(FragmentRepository fragments) {
        this.fragments = fragments;
    }

    @Override
    public Fragment save(Fragment fragment) {
        return fragments.save(fragment);
    }

    @Override
    public Optional<Fragment> findByIdAndProjectId(UUID id, UUID projectId) {
        return fragments.findByIdAndProjectId(id, projectId);
    }

    @Override
    public List<Fragment> findByProjectIdRecentFirst(UUID projectId) {
        return fragments.findByProjectIdOrderByLastPracticedAtDesc(projectId);
    }

    @Override
    public List<Fragment> findByUserIdRecentFirst(UUID userId) {
        return fragments.findByUserIdRecentFirst(userId);
    }

    /** Сброс {@code active_fragment_id} делает сама БД: внешний ключ с {@code on delete set null}. */
    @Override
    public void deleteById(UUID id) {
        fragments.deleteById(id);
    }
}
