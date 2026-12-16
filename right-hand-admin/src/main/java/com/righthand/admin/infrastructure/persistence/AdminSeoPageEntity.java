package com.righthand.admin.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_admin_seo_page")
public class AdminSeoPageEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 512)
    private String path;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(length = 500)
    private String keywords;

    @Column(length = 100)
    private String robots;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminSeoPageEntity() {
    }

    public AdminSeoPageEntity(String path, String title, String description, String keywords, String robots, boolean enabled, Instant now) {
        this.path = path;
        this.title = title;
        this.description = description;
        this.keywords = keywords;
        this.robots = robots;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String title, String description, String keywords, String robots, boolean enabled, Instant now) {
        this.title = title;
        this.description = description;
        this.keywords = keywords;
        this.robots = robots;
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public Long getId() { return id; }
    public String getPath() { return path; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public String getKeywords() { return keywords; }
    public String getRobots() { return robots; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
