package com.xnacro.hazri.server.room;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Request and response DTO records for classroom setup and calibration.
 */
public final class RoomDtos {

    private RoomDtos() {
    }

    public record CreateRoomRequest(
            @NotBlank @Size(max = 100) String name,
            @NotBlank @Size(max = 100) String building,
            @DecimalMin("-90.0") @DecimalMax("90.0") double centerLat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double centerLng,
            @Min(5) @Max(300) double radiusM
    ) {
    }

    public record CalibrationSample(
            @DecimalMin("-90.0") @DecimalMax("90.0") double lat,
            @DecimalMin("-180.0") @DecimalMax("180.0") double lng,
            @Min(0) double accuracyM
    ) {
    }

    public record RawWifiScanEntry(
            @NotBlank @Size(max = 64) String bssid,
            @Min(-127) @Max(0) int rssiDbm
    ) {
    }

    public record CalibrateRoomRequest(
            @NotEmpty @Size(max = 30) List<@Valid CalibrationSample> locationSamples,
            @Size(max = 60) List<@Valid RawWifiScanEntry> wifiScans,
            @Min(5) @Max(300) Double radiusM
    ) {
    }

    public record RoomResponse(
            UUID id,
            String name,
            String building,
            double centerLat,
            double centerLng,
            double radiusM,
            Instant calibratedAt,
            int wifiBaselineApCount
    ) {
    }
}
