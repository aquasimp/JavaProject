package com.xnacro.hazri.server.attendance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.UUID;

public interface AttemptLocationSampleRepository extends JpaRepository<AttemptLocationSample, UUID> {

    @Modifying
    @Query("DELETE FROM AttemptLocationSample s WHERE s.createdAt < :cutoff")
    int deleteCreatedBefore(Instant cutoff);
}
