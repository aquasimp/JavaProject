package com.xnacro.hazri.server.device;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface DeviceChallengeRepository extends JpaRepository<DeviceChallenge, UUID> {

    Optional<DeviceChallenge> findTopByStudentIdOrderByIssuedAtDesc(UUID studentId);
}
