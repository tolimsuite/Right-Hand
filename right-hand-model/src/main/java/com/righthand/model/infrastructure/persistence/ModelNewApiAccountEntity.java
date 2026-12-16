package com.righthand.model.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "rh_model_newapi_account")
public class ModelNewApiAccountEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "upstream_user_id")
    private Long upstreamUserId;
    @Column(name = "access_token", length = 2048)
    private String accessToken;
    @Column(name = "access_token_hint", length = 32)
    private String accessTokenHint;
    @Column(name = "group_name", length = 128)
    private String groupName;
    @Column(name = "token_id")
    private Long tokenId;
    @Column(name = "updated_by", length = 128)
    private String updatedBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelNewApiAccountEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Long getUpstreamUserId() { return upstreamUserId; }
    public void setUpstreamUserId(Long upstreamUserId) { this.upstreamUserId = upstreamUserId; }
    public String getAccessToken() { return accessToken; }
    public void setAccessToken(String accessToken) { this.accessToken = accessToken; }
    public String getAccessTokenHint() { return accessTokenHint; }
    public void setAccessTokenHint(String accessTokenHint) { this.accessTokenHint = accessTokenHint; }
    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }
    public Long getTokenId() { return tokenId; }
    public void setTokenId(Long tokenId) { this.tokenId = tokenId; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
