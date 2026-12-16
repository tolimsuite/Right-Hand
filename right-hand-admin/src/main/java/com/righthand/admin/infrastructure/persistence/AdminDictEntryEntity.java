package com.righthand.admin.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "rh_admin_dict_entry")
public class AdminDictEntryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "type_id", nullable = false)
    private long typeId;

    @Column(nullable = false, length = 128)
    private String label;

    @Column(name = "entry_value", nullable = false, length = 128)
    private String entryValue;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminDictEntryEntity() {
    }

    public AdminDictEntryEntity(long typeId, String label, String entryValue, int sortOrder, boolean enabled, Instant now) {
        this.typeId = typeId;
        this.label = label;
        this.entryValue = entryValue;
        this.sortOrder = sortOrder;
        this.enabled = enabled;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void update(String label, String entryValue, int sortOrder, boolean enabled, Instant now) {
        this.label = label;
        this.entryValue = entryValue;
        this.sortOrder = sortOrder;
        this.enabled = enabled;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getTypeId() {
        return typeId;
    }

    public String getLabel() {
        return label;
    }

    public String getEntryValue() {
        return entryValue;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
