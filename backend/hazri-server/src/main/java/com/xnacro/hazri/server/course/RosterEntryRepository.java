package com.xnacro.hazri.server.course;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RosterEntryRepository extends JpaRepository<RosterEntry, UUID> {

    List<RosterEntry> findByCourseIdOrderByRollNoAsc(UUID courseId);

    Optional<RosterEntry> findByCourseIdAndRollNoIgnoreCase(UUID courseId, String rollNo);

    List<RosterEntry> findByRollNoIgnoreCaseAndActivatedAtIsNull(String rollNo);
}
