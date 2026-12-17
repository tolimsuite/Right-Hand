package com.righthand.mgt.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_mgt_prompt")
public class MgtPromptEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(length = 64)
    private String category;

    @Column(length = 500)
    private String tags;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MgtPromptEntity() {
    }

    public MgtPromptEntity(String title, String content, String category, String tags, boolean enabled, Instant now) {
        this.title = title;
        this.content = content;
        this.category = category;
        this.tags = tags;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String title, String content, String category, String tags, boolean enabled, Instant now) {
        this.title = title;
        this.content = content;
        this.category = category;
        this.tags = tags;
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getContent() { return content; }
    public String getCategory() { return category; }
    public String getTags() { return tags; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
