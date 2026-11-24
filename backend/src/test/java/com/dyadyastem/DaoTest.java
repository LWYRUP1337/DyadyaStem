package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.dyadyastem.dao.FragmentDao;
import com.dyadyastem.dao.ProjectDao;
import com.dyadyastem.dao.ProjectStateDao;
import com.dyadyastem.dao.UserDao;
import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.domain.User;

/**
 * Договорённости DAO из {@code com.dyadyastem.dao.package-info}, проверенные на текущей реализации (Postgres).
 * Любая будущая реализация DAO должна проходить эти же проверки.
 */
class DaoTest extends PostgresTest {

    @Autowired
    UserDao users;
    @Autowired
    ProjectDao projects;
    @Autowired
    ProjectStateDao states;
    @Autowired
    FragmentDao fragments;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void duplicateEmailIsReportedAsDuplicateKey() {
        String email = UUID.randomUUID() + "@test.local";
        users.insert(new User(email, "hash"));

        // не исключение Hibernate или драйвера, а общее исключение Spring — сервис не зависит от технологии
        assertThatThrownBy(() -> users.insert(new User(email, "hash"))).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void saveWritesChangesMadeOutsideTransaction() {
        Project project = projects.save(new Project(newUser(), "Проект", null, SeparationModel.HTDEMUCS));

        // изменения вне транзакции попадают в БД только через явный save — так работает любая реализация DAO
        project.setStatus(ProjectStatus.ERROR);
        project.setErrorMessage("Ошибка");
        projects.save(project);

        assertThat(jdbc.queryForObject("select status from projects where id = ?", String.class, project.getId()))
                .isEqualTo("error");
    }

    @Test
    void projectsAreScopedToOwnerAndSortedNewestFirst() {
        User owner = newUser();
        Project older = projects.save(new Project(owner, "Старый", null, SeparationModel.HTDEMUCS));
        Project newer = projects.save(new Project(owner, "Новый", null, SeparationModel.HTDEMUCS_6S));
        setCreatedAt(older, "2026-10-01T00:00:00Z");
        setCreatedAt(newer, "2026-10-02T00:00:00Z");

        assertThat(projects.findByUserIdNewestFirst(owner.getId())).extracting(Project::getId)
                .containsExactly(newer.getId(), older.getId());
        assertThat(projects.countByUserIdAndStatus(owner.getId(), ProjectStatus.PROCESSING)).isEqualTo(2);
        assertThat(projects.findByIdAndUserId(older.getId(), owner.getId())).isPresent();
        assertThat(projects.findByIdAndUserId(older.getId(), newUser().getId())).isEmpty();
    }

    @Test
    void deletingActiveFragmentResetsStatePointer() {
        Project project = projects.save(new Project(newUser(), "Проект", null, SeparationModel.HTDEMUCS));
        ProjectState state = states.save(new ProjectState(project));
        Fragment fragment = fragments.save(new Fragment(project, "Новый фрагмент", 10, 20, 1, 1, null, null));
        state.setActiveFragment(fragment);
        states.save(state);

        assertThat(fragments.findByProjectIdRecentFirst(project.getId())).extracting(Fragment::getId)
                .containsExactly(fragment.getId());
        fragments.deleteById(fragment.getId());

        assertThat(fragments.findByIdAndProjectId(fragment.getId(), project.getId())).isEmpty();
        assertThat(jdbc.queryForObject("select active_fragment_id from project_states where project_id = ?",
                UUID.class, project.getId())).isNull();
    }

    private User newUser() {
        return users.insert(new User(UUID.randomUUID() + "@test.local", "hash"));
    }

    private void setCreatedAt(Project project, String instant) {
        jdbc.update("update projects set created_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.parse(instant)), project.getId());
    }
}
