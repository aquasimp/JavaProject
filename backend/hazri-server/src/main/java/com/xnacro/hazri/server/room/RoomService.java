package com.xnacro.hazri.server.room;

import com.xnacro.hazri.core.geo.GeoMath;
import com.xnacro.hazri.server.audit.AuditService;
import com.xnacro.hazri.server.auth.AuthenticatedUser;
import com.xnacro.hazri.server.common.CryptoService;
import com.xnacro.hazri.server.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages classrooms and calibration of geofence anchors and hashed Wi-Fi baselines (§5.4, §6).
 */
@Service
public class RoomService {

    private static final TypeReference<Map<String, Integer>> MAP_TYPE = new TypeReference<>() {};

    private final RoomRepository roomRepository;
    private final CryptoService cryptoService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RoomService(
            RoomRepository roomRepository,
            CryptoService cryptoService,
            AuditService auditService,
            ObjectMapper objectMapper,
            Clock clock
    ) {
        this.roomRepository = roomRepository;
        this.cryptoService = cryptoService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<RoomDtos.RoomResponse> listRooms() {
        return roomRepository.findAllByOrderByBuildingAscNameAsc().stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public RoomDtos.RoomResponse createRoom(
            RoomDtos.CreateRoomRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Room room = new Room(
                UUID.randomUUID(),
                request.name().trim(),
                request.building().trim(),
                request.centerLat(),
                request.centerLng(),
                request.radiusM(),
                null,
                "{}"
        );
        roomRepository.save(room);
        auditService.record(principal.userId(), "ROOM_CREATED", "Room", room.getId().toString(),
                Map.of("name", room.getName(), "building", room.getBuilding()), clientIp);
        return toDto(room);
    }

    @Transactional
    public RoomDtos.RoomResponse calibrateRoom(
            UUID roomId,
            RoomDtos.CalibrateRoomRequest request,
            AuthenticatedUser principal,
            String clientIp
    ) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new NotFoundException("Room not found"));

        double medianLat = GeoMath.median(request.locationSamples().stream()
                .map(RoomDtos.CalibrationSample::lat).toList());
        double medianLng = GeoMath.median(request.locationSamples().stream()
                .map(RoomDtos.CalibrationSample::lng).toList());

        Map<String, Integer> hashedBaseline = hashAndAverageWifi(request.wifiScans());
        String baselineJson = objectMapper.writeValueAsString(hashedBaseline);
        double effectiveRadius = request.radiusM() != null ? request.radiusM() : room.getRadiusM();
        Instant now = clock.instant();

        room.updateCalibration(medianLat, medianLng, effectiveRadius, baselineJson, now);
        roomRepository.save(room);

        auditService.record(principal.userId(), "ROOM_CALIBRATED", "Room", room.getId().toString(),
                Map.of("apCount", hashedBaseline.size()), clientIp);
        return toDto(room);
    }

    public Map<String, Integer> hashAndAverageWifi(List<RoomDtos.RawWifiScanEntry> rawScans) {
        if (rawScans == null || rawScans.isEmpty()) {
            return Map.of();
        }
        Map<String, List<Integer>> grouped = new HashMap<>();
        for (RoomDtos.RawWifiScanEntry entry : rawScans) {
            // Never store raw BSSIDs; hash with server pepper before persisting or comparing.
            String hashed = cryptoService.hashWithPepper(entry.bssid().trim().toLowerCase());
            grouped.computeIfAbsent(hashed, ignored -> new ArrayList<>()).add(entry.rssiDbm());
        }
        Map<String, Integer> averaged = new HashMap<>();
        for (Map.Entry<String, List<Integer>> e : grouped.entrySet()) {
            int avg = (int) Math.round(e.getValue().stream().mapToInt(Integer::intValue).average().orElse(-95));
            averaged.put(e.getKey(), avg);
        }
        return averaged;
    }

    public Map<String, Integer> parseBaselineJson(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        return objectMapper.readValue(json, MAP_TYPE);
    }

    private RoomDtos.RoomResponse toDto(Room r) {
        int apCount = parseBaselineJson(r.getWifiBaselineJson()).size();
        return new RoomDtos.RoomResponse(
                r.getId(), r.getName(), r.getBuilding(),
                r.getCenterLat(), r.getCenterLng(), r.getRadiusM(),
                r.getCalibratedAt(), apCount
        );
    }
}
