package com.dyadyastem.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Immutable
@Table(name = "tracks")
public class Track {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Convert(converter = StemType.Converter.class)
    @Column(name = "stem_type", nullable = false, length = 16, updatable = false)
    private StemType stemType;

    @Column(name = "file_key", nullable = false, updatable = false)
    private String fileKey;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    protected Track() {
    }

    public UUID getId() {
        return id;
    }

    public Project getProject() {
        return project;
    }

    public StemType getStemType() {
        return stemType;
    }

    public String getFileKey() {
        return fileKey;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
