package com.xnacro.hazri.server.session;

import com.xnacro.hazri.core.exception.ConflictException;

import java.time.Instant;

/**
 * State Pattern enforcing valid transitions across {@link SessionStatus} values (§8).
 */
public sealed interface SessionState
        permits SessionState.ScheduledState, SessionState.OpenState, SessionState.ClosedState, SessionState.CancelledState {

    static SessionState forStatus(SessionStatus status) {
        return switch (status) {
            case SCHEDULED -> ScheduledState.INSTANCE;
            case OPEN -> OpenState.INSTANCE;
            case CLOSED -> ClosedState.INSTANCE;
            case CANCELLED -> CancelledState.INSTANCE;
        };
    }

    default SessionStatus open(ClassSession session, Instant now) {
        throw new ConflictException("Cannot open session from state " + session.getStatus());
    }

    default SessionStatus close(ClassSession session, Instant now) {
        throw new ConflictException("Cannot close session from state " + session.getStatus());
    }

    default SessionStatus extend(ClassSession session, Instant newClosesAt, Instant now) {
        throw new ConflictException("Cannot extend session from state " + session.getStatus());
    }

    default SessionStatus cancel(ClassSession session, Instant now) {
        throw new ConflictException("Cannot cancel session from state " + session.getStatus());
    }

    final class ScheduledState implements SessionState {
        static final ScheduledState INSTANCE = new ScheduledState();

        @Override
        public SessionStatus open(ClassSession session, Instant now) {
            return SessionStatus.OPEN;
        }

        @Override
        public SessionStatus cancel(ClassSession session, Instant now) {
            return SessionStatus.CANCELLED;
        }
    }

    final class OpenState implements SessionState {
        static final OpenState INSTANCE = new OpenState();

        @Override
        public SessionStatus close(ClassSession session, Instant now) {
            return SessionStatus.CLOSED;
        }

        @Override
        public SessionStatus extend(ClassSession session, Instant newClosesAt, Instant now) {
            if (!newClosesAt.isAfter(now) || !newClosesAt.isAfter(session.getClosesAt())) {
                throw new ConflictException("Extended closing time must be after the current close time");
            }
            return SessionStatus.OPEN;
        }

        @Override
        public SessionStatus cancel(ClassSession session, Instant now) {
            return SessionStatus.CANCELLED;
        }
    }

    final class ClosedState implements SessionState {
        static final ClosedState INSTANCE = new ClosedState();
    }

    final class CancelledState implements SessionState {
        static final CancelledState INSTANCE = new CancelledState();
    }
}
