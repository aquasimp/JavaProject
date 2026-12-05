package com.xnacro.hazri.server.user;

/**
 * Lifecycle state of a user account. Accounts are never deleted to preserve attendance history.
 */
public enum UserStatus {
    INVITED,
    ACTIVE,
    DISABLED
}
