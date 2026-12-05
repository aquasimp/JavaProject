package com.xnacro.hazri.server.user;

/**
 * Authorization roles stored as discriminator values in {@code users.role}.
 */
public enum UserRole {
    STUDENT,
    TEACHER,
    ADMIN
}
