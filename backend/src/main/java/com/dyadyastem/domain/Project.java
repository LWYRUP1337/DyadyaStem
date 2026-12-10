package com.dyadyastem.domain;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@DynamicUpdate
@Table(name = "projects")
public class Project {

    @Id
    @GeneratedValue
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "song_title", length = 100)
    private String songTitle;

    @Convert(converter = ProjectStatus.Converter.class)
    @Column(nullable = false, length = 16)
    private ProjectStatus status;

    @Convert(converter = SeparationModel.Converter.class)
    @Column(nullable = false, length = 16)
    private SeparationModel model;

    @Column(name = "file_hash", length = 64, updatable = false)
    private String fileHash;

    @Column(name = "duration_sec")
    private Integer durationSec;

    @Column(name = "source_url", length = 2048)
    private String sourceUrl;

    @Column(name = "source_file_key")
    private String sourceFileKey;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Project() {
    }

    public Project(User user, String name, String songTitle, SeparationModel model) {
        this(user, name, songTitle, model, null);
    }

    public Project(User user, String name, String songTitle, SeparationModel model, String fileHash) {
        this.user = user;
        this.name = name;
        this.songTitle = songTitle;
        this.model = model;
        this.fileHash = fileHash;
        this.status = ProjectStatus.PROCESSING;
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSongTitle() {
        return songTitle;
    }

    public void setSongTitle(String songTitle) {
        this.songTitle = songTitle;
    }

    public ProjectStatus getStatus() {
        return status;
    }

    public void setStatus(ProjectStatus status) {
        this.status = status;
    }

    public SeparationModel getModel() {
        return model;
    }

    public Integer getDurationSec() {
        return durationSec;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public String getSourceFileKey() {
        return sourceFileKey;
    }

    public void setSourceFileKey(String sourceFileKey) {
        this.sourceFileKey = sourceFileKey;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
