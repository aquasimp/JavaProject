package com.xnacro.hazri.server.device;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface DeviceChallengeRepository extends JpaRepository<DeviceChallenge, UUID> {

    Optional<DeviceChallenge> findTopByStudentIdOrderByIssuedAtDesc(UUID studentId);

    @Modifying
    @Query("DELETE FROM DeviceChallenge dc WHERE dc.expiresAt < :cutoff")
    int deleteExpiredBefore(Instant cutoff);
}
