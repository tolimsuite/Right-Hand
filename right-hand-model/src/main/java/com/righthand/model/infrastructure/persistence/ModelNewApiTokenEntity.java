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
@Table(name = "rh_model_newapi_token")
public class ModelNewApiTokenEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "provider_id", nullable = false)
    private Long providerId;
    @Column(name = "upstream_token_id", nullable = false)
    private Long upstreamTokenId;
    @Column(name = "name", length = 128)
    private String name;
    @Column(name = "group_name", nullable = false, length = 128)
    private String groupName;
    @Column(name = "status", nullable = false, length = 24)
    private String status;
    @Column(name = "remain_quota", nullable = false)
    private Long remainQuota;
    @Column(name = "used_quota", nullable = false)
    private Long usedQuota;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModelNewApiTokenEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Long getUpstreamTokenId() { return upstreamTokenId; }
    public void setUpstreamTokenId(Long upstreamTokenId) { this.upstreamTokenId = upstreamTokenId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getRemainQuota() { return remainQuota; }
    public void setRemainQuota(Long remainQuota) { this.remainQuota = remainQuota; }
    public Long getUsedQuota() { return usedQuota; }
    public void setUsedQuota(Long usedQuota) { this.usedQuota = usedQuota; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
