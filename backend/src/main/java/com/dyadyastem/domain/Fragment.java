package com.dyadyastem.domain;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "fragments")
public class Fragment {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(name = "loop_start", nullable = false)
    private double loopStart;

    @Column(name = "loop_end", nullable = false)
    private double loopEnd;

    @Column(name = "master_volume", nullable = false)
    private double masterVolume;

    @Column(name = "tempo_ratio", nullable = false)
    private double tempoRatio;

    @Column(name = "best_tempo_ratio", nullable = false)
    private double bestTempoRatio;

    @Column(name = "practice_count", nullable = false)
    private int practiceCount;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "stem_volumes")
    private Map<String, StemMix> stemVolumes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "speed_ramp_config")
    private SpeedRampConfig speedRampConfig;

    @Column(name = "last_practiced_at", nullable = false)
    private Instant lastPracticedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Fragment() {
    }

    public Fragment(Project project, String name, double loopStart, double loopEnd, double masterVolume,
            double tempoRatio, Map<String, StemMix> stemVolumes, SpeedRampConfig speedRampConfig) {
        this.project = project;
        this.name = name;
        this.loopStart = loopStart;
        this.loopEnd = loopEnd;
        this.masterVolume = masterVolume;
        this.tempoRatio = tempoRatio;
        this.bestTempoRatio = tempoRatio;
        this.practiceCount = 1;
        this.stemVolumes = stemVolumes;
        this.speedRampConfig = speedRampConfig;
        this.lastPracticedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public Project getProject() {
        return project;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getLoopStart() {
        return loopStart;
    }

    public void setLoopStart(double loopStart) {
        this.loopStart = loopStart;
    }

    public double getLoopEnd() {
        return loopEnd;
    }

    public void setLoopEnd(double loopEnd) {
        this.loopEnd = loopEnd;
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
        this.bestTempoRatio = Math.max(bestTempoRatio, tempoRatio);
    }

    public double getBestTempoRatio() {
        return bestTempoRatio;
    }

    public int getPracticeCount() {
        return practiceCount;
    }

    public Map<String, StemMix> getStemVolumes() {
        return stemVolumes;
    }

    public void setStemVolumes(Map<String, StemMix> stemVolumes) {
        this.stemVolumes = stemVolumes;
    }

    public SpeedRampConfig getSpeedRampConfig() {
        return speedRampConfig;
    }

    public void setSpeedRampConfig(SpeedRampConfig speedRampConfig) {
        this.speedRampConfig = speedRampConfig;
    }

    public Instant getLastPracticedAt() {
        return lastPracticedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void touch() {
        this.lastPracticedAt = Instant.now();
    }

    public void open() {
        this.practiceCount++;
        touch();
    }
}
