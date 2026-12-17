package com.righthand.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "rh_identity_user")
public class IdentityUserEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 512)
    private String issuer;

    @Column(nullable = false, length = 255)
    private String subject;

    @Column(length = 128)
    private String username;

    @Column(length = 320)
    private String email;

    @Column(name = "user_type", nullable = false, length = 32)
    private String userType;

    @Column(name = "avatar_url", length = 1024)
    private String avatarUrl;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected IdentityUserEntity() {
    }

    public IdentityUserEntity(
            String issuer, String subject, String username, String email, String avatarUrl, String userType, Instant now) {
        this.issuer = issuer;
        this.subject = subject;
        this.username = username;
        this.email = email;
        this.avatarUrl = avatarUrl;
        this.userType = userType;
        this.status = "ACTIVE";
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void syncProfile(String username, String email, String avatarUrl, String userType, Instant now) {
        if (!Objects.equals(this.username, username)
                || !Objects.equals(this.email, email)
                || !Objects.equals(this.avatarUrl, avatarUrl)
                || !Objects.equals(this.userType, userType)) {
            this.username = username;
            this.email = email;
            this.avatarUrl = avatarUrl;
            this.userType = userType;
            this.updatedAt = now;
        }
    }

    public Long getId() {
        return id;
    }

    public String getIssuer() {
        return issuer;
    }

    public String getSubject() {
        return subject;
    }

    public String getUsername() {
        return username;
    }

    public String getEmail() {
        return email;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public String getUserType() {
        return userType;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
