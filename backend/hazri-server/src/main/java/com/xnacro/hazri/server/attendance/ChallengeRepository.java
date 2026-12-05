package com.xnacro.hazri.server.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface ChallengeRepository extends JpaRepository<Challenge, UUID> {

    @Modifying
    @Query("DELETE FROM Challenge c WHERE c.expiresAt < :cutoff")
    int deleteExpiredBefore(Instant cutoff);
}
