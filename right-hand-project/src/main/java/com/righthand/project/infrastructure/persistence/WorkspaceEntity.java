package com.righthand.project.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_canvas_workspace")
public class WorkspaceEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private long projectId;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false)
    private long revision;

    @Column(name = "event_seq", nullable = false)
    private long eventSeq;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected WorkspaceEntity() {
    }

    public WorkspaceEntity(long projectId, String title, Instant now) {
        this.projectId = projectId;
        this.title = title;
        this.revision = 0L;
        this.eventSeq = 0L;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void advance(Instant now) {
        this.revision += 1L;
        this.eventSeq += 1L;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getProjectId() {
        return projectId;
    }

    public String getTitle() {
        return title;
    }

    public long getRevision() {
        return revision;
    }

    public long getEventSeq() {
        return eventSeq;
    }
}
