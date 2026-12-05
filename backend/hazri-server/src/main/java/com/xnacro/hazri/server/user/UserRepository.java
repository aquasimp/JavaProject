package com.xnacro.hazri.server.user;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    @Query("SELECT s FROM Student s WHERE LOWER(s.rollNo) = LOWER(:rollNo)")
    Optional<Student> findStudentByRollNo(String rollNo);
}
