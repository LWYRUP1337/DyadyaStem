package com.dyadyastem.dao;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.dyadyastem.domain.Fragment;

/** Сохранённые фрагменты (лупы) проекта. */
public interface FragmentDao {

    Fragment save(Fragment fragment);

    /** Фрагмент, только если он принадлежит проекту. */
    Optional<Fragment> findByIdAndProjectId(UUID id, UUID projectId);

    /** Фрагменты проекта, недавно практиковавшиеся сверху (сайдбар «Мои фрагменты»). */
    List<Fragment> findByProjectIdRecentFirst(UUID projectId);

    /** Удаляет фрагмент; ссылка на него из черновика ({@code active_fragment_id}) сбрасывается в null. */
    void deleteById(UUID id);
}
