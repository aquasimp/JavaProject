package com.xnacro.hazri.server.admin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Dynamic admin-configurable security and threshold override stored in {@code system_settings}.
 */
@Entity
@Table(name = "system_settings")
public class SystemSetting {

    @Id
    @Column(name = "setting_key", length = 100)
    private String settingKey;

    @Column(name = "setting_value", nullable = false, length = 500)
    private String settingValue;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by")
    private UUID updatedBy;

    protected SystemSetting() {
    }

    public SystemSetting(String settingKey, String settingValue, Instant updatedAt, UUID updatedBy) {
        this.settingKey = Objects.requireNonNull(settingKey);
        this.settingValue = Objects.requireNonNull(settingValue);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.updatedBy = updatedBy;
    }

    public String getSettingKey() { return settingKey; }
    public String getSettingValue() { return settingValue; }
    public Instant getUpdatedAt() { return updatedAt; }
    public UUID getUpdatedBy() { return updatedBy; }

    public void update(String newValue, Instant when, UUID actorId) {
        this.settingValue = Objects.requireNonNull(newValue);
        this.updatedAt = Objects.requireNonNull(when);
        this.updatedBy = actorId;
    }
}
