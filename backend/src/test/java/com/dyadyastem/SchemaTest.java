package com.dyadyastem;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import com.dyadyastem.domain.Fragment;
import com.dyadyastem.domain.Project;
import com.dyadyastem.domain.ProjectState;
import com.dyadyastem.domain.ProjectStatus;
import com.dyadyastem.domain.SeparationModel;
import com.dyadyastem.domain.SpeedRampConfig;
import com.dyadyastem.domain.StemMix;
import com.dyadyastem.domain.StemType;
import com.dyadyastem.domain.Track;
import com.dyadyastem.domain.User;
import com.dyadyastem.repository.FragmentRepository;
import com.dyadyastem.repository.ProjectRepository;
import com.dyadyastem.repository.ProjectStateRepository;
import com.dyadyastem.repository.TrackRepository;
import com.dyadyastem.repository.UserRepository;

class SchemaTest extends PostgresTest {

    @Autowired
    UserRepository users;
    @Autowired
    ProjectRepository projects;
    @Autowired
    ProjectStateRepository states;
    @Autowired
    FragmentRepository fragments;
    @Autowired
    TrackRepository tracks;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    TransactionTemplate tx;

    @Test
    void storesStateAndFragmentsAsContractJson() {
        Project project = newProject();
        Map<String, StemMix> mix = Map.of("vocals", new StemMix(0.8, false, true));
        SpeedRampConfig ramp = new SpeedRampConfig(3, 5, 150);

        UUID fragmentId = tx.execute(s -> {
            Fragment fragment = fragments.save(new Fragment(project, "Новый фрагмент", 84, 110, 1.0, 0.85, mix, ramp));
            ProjectState state = states.findById(project.getId()).orElseThrow();
            state.setActiveFragment(fragment);
            state.setStemVolumes(mix);
            return fragment.getId();
        });

        Fragment loaded = tx.execute(s -> {
            Fragment f = fragments.findByIdAndProjectId(fragmentId, project.getId()).orElseThrow();
            f.setTempoRatio(0.9);
            f.setTempoRatio(0.8);
            return f;
        });
        assertThat(loaded.getStemVolumes()).containsEntry("vocals", new StemMix(0.8, false, true));
        assertThat(loaded.getSpeedRampConfig()).isEqualTo(ramp);
        assertThat(loaded.getBestTempoRatio()).isEqualTo(0.9);
        assertThat(loaded.getPracticeCount()).isEqualTo(1);

        String rampJson = jdbc.queryForObject("select speed_ramp_config::text from fragments where id = ?", String.class, fragmentId);
        assertThat(rampJson).contains("\"repeats_to_speedup\"", "\"step_percent\"", "\"max_percent\"");

        fragments.deleteById(fragmentId);
        UUID active = jdbc.queryForObject("select active_fragment_id from project_states where project_id = ?", UUID.class, project.getId());
        assertThat(active).isNull();
    }

    @Test
    void readsTracksWrittenByWorkerAndCascadesProjectDelete() {
        Project project = newProject();
        jdbc.update("insert into tracks (id, project_id, stem_type, file_key) values (?, ?, 'drums', 'stems/x/drums.mp3')",
                UUID.randomUUID(), project.getId());
        jdbc.update("update projects set status = 'ready', duration_sec = 193 where id = ?", project.getId());

        assertThat(tracks.findByProjectId(project.getId())).extracting(Track::getStemType).containsExactly(StemType.DRUMS);
        assertThat(projects.findById(project.getId()).orElseThrow().getStatus()).isEqualTo(ProjectStatus.READY);

        projects.deleteById(project.getId());
        assertThat(tracks.findByProjectId(project.getId())).isEmpty();
        assertThat(states.findById(project.getId())).isEmpty();
    }

    @Test
    void rejectsFragmentShorterThanOneSecond() {
        Project project = newProject();
        assertThatThrownBy(() -> fragments.save(new Fragment(project, "x", 10, 10.5, 1, 1, null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enforcesEnumChecksAndUniqueStemPerProject() {
        // CHECK-ограничения из V1__init.sql: в БД попадают только значения перечислений строчными буквами
        Project project = newProject();
        assertThatThrownBy(() -> jdbc.update("update projects set status = 'READY' where id = ?", project.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("update projects set model = 'mdx' where id = ?", project.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertTrack(project, "flute")).isInstanceOf(DataIntegrityViolationException.class);

        // unique(project_id, stem_type): воркер не может записать два стема одного типа в один проект
        insertTrack(project, "vocals");
        assertThatThrownBy(() -> insertTrack(project, "vocals")).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateEmail() {
        String email = UUID.randomUUID() + "@test.local";
        users.saveAndFlush(new User(email, "hash"));
        assertThatThrownBy(() -> users.saveAndFlush(new User(email, "hash")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertTrack(Project project, String stemType) {
        jdbc.update("insert into tracks (id, project_id, stem_type, file_key) values (?, ?, ?, 'stems/x.mp3')",
                UUID.randomUUID(), project.getId(), stemType);
    }

    private Project newProject() {
        return tx.execute(s -> {
            User user = users.save(new User(UUID.randomUUID() + "@test.local", "hash"));
            Project project = projects.save(new Project(user, "Проект", null, SeparationModel.HTDEMUCS_6S));
            states.save(new ProjectState(project));
            return project;
        });
    }
}
