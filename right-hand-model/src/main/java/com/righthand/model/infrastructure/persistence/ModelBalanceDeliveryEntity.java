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
@Table(name = "rh_model_balance_delivery")
public class ModelBalanceDeliveryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "incident_id")
    private Long incidentId;
    @Column(name = "provider_id")
    private Long providerId;
    @Column(name = "recipient_id", nullable = false)
    private Long recipientId;
    @Column(name = "channel", nullable = false, length = 16)
    private String channel;
    @Column(name = "delivery_type", nullable = false, length = 16)
    private String deliveryType;
    @Column(name = "status", nullable = false, length = 16)
    private String status;
    @Column(name = "message_id", length = 128)
    private String messageId;
    @Column(name = "error_message", length = 300)
    private String errorMessage;
    @Column(name = "attempted_at", nullable = false)
    private Instant attemptedAt;
    @Column(name = "succeeded_at")
    private Instant succeededAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public ModelBalanceDeliveryEntity() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getIncidentId() { return incidentId; }
    public void setIncidentId(Long incidentId) { this.incidentId = incidentId; }
    public Long getProviderId() { return providerId; }
    public void setProviderId(Long providerId) { this.providerId = providerId; }
    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }
    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getDeliveryType() { return deliveryType; }
    public void setDeliveryType(String deliveryType) { this.deliveryType = deliveryType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getMessageId() { return messageId; }
    public void setMessageId(String messageId) { this.messageId = messageId; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public Instant getAttemptedAt() { return attemptedAt; }
    public void setAttemptedAt(Instant attemptedAt) { this.attemptedAt = attemptedAt; }
    public Instant getSucceededAt() { return succeededAt; }
    public void setSucceededAt(Instant succeededAt) { this.succeededAt = succeededAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
