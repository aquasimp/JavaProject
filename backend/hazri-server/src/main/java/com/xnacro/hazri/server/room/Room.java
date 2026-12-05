package com.xnacro.hazri.server.room;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Physical classroom entity storing geofence center, radius, and hashed Wi-Fi AP baseline (§6).
 */
@Entity
@Table(name = "rooms")
public class Room {

    @Id
    private UUID id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "building", nullable = false, length = 100)
    private String building;

    @Column(name = "center_lat", nullable = false)
    private double centerLat;

    @Column(name = "center_lng", nullable = false)
    private double centerLng;

    @Column(name = "radius_m", nullable = false)
    private double radiusM;

    @Column(name = "calibrated_at")
    private Instant calibratedAt;

    @Column(name = "wifi_baseline_json", nullable = false, columnDefinition = "TEXT")
    private String wifiBaselineJson;

    protected Room() {
    }

    public Room(
            UUID id,
            String name,
            String building,
            double centerLat,
            double centerLng,
            double radiusM,
            Instant calibratedAt,
            String wifiBaselineJson
    ) {
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
        this.building = Objects.requireNonNull(building);
        this.centerLat = centerLat;
        this.centerLng = centerLng;
        this.radiusM = radiusM;
        this.calibratedAt = calibratedAt;
        this.wifiBaselineJson = wifiBaselineJson == null ? "{}" : wifiBaselineJson;
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public String getBuilding() { return building; }
    public double getCenterLat() { return centerLat; }
    public double getCenterLng() { return centerLng; }
    public double getRadiusM() { return radiusM; }
    public Instant getCalibratedAt() { return calibratedAt; }
    public String getWifiBaselineJson() { return wifiBaselineJson; }

    public void updateCalibration(
            double centerLat,
            double centerLng,
            double radiusM,
            String wifiBaselineJson,
            Instant calibratedAt
    ) {
        this.centerLat = centerLat;
        this.centerLng = centerLng;
        this.radiusM = radiusM;
        this.wifiBaselineJson = wifiBaselineJson == null ? "{}" : wifiBaselineJson;
        this.calibratedAt = Objects.requireNonNull(calibratedAt);
    }
}
