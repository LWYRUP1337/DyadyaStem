package com.dyadyastem.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@DynamicUpdate
@Table(name = "project_states")
public class ProjectState {

    @Id
    @Column(name = "project_id")
    private UUID projectId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "active_fragment_id")
    private Fragment activeFragment;

    @Column(name = "master_volume", nullable = false)
    private double masterVolume = 1.0;

    @Column(name = "tempo_ratio", nullable = false)
    private double tempoRatio = 1.0;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "stem_volumes")
    private Map<String, StemMix> stemVolumes;

    @Column(name = "loop_start")
    private Double loopStart;

    @Column(name = "loop_end")
    private Double loopEnd;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "speed_ramp_config")
    private SpeedRampConfig speedRampConfig;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProjectState() {
    }

    public ProjectState(Project project) {
        this.project = project;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public Project getProject() {
        return project;
    }

    public Fragment getActiveFragment() {
        return activeFragment;
    }

    public void setActiveFragment(Fragment activeFragment) {
        this.activeFragment = activeFragment;
    }

    public double getMasterVolume() {
        return masterVolume;
    }

    public void setMasterVolume(double masterVolume) {
        this.masterVolume = masterVolume;
    }

    public double getTempoRatio() {
        return tempoRatio;
    }

    public void setTempoRatio(double tempoRatio) {
        this.tempoRatio = tempoRatio;
    }

    public Map<String, StemMix> getStemVolumes() {
        return stemVolumes;
    }

    public void setStemVolumes(Map<String, StemMix> stemVolumes) {
        this.stemVolumes = stemVolumes;
    }

    public Double getLoopStart() {
        return loopStart;
    }

    public void setLoopStart(Double loopStart) {
        this.loopStart = loopStart;
    }

    public Double getLoopEnd() {
        return loopEnd;
    }

    public void setLoopEnd(Double loopEnd) {
        this.loopEnd = loopEnd;
    }

    public SpeedRampConfig getSpeedRampConfig() {
        return speedRampConfig;
    }

    public void setSpeedRampConfig(SpeedRampConfig speedRampConfig) {
        this.speedRampConfig = speedRampConfig;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
