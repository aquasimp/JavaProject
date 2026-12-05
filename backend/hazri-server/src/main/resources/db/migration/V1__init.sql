-- Hazri core schema (compatible with PostgreSQL 16 and H2)

CREATE SEQUENCE audit_log_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE users (
    id UUID PRIMARY KEY,
    role VARCHAR(20) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL UNIQUE,
    roll_no VARCHAR(40) UNIQUE,
    employee_id VARCHAR(40),
    password_hash VARCHAR(255) NOT NULL,
    status VARCHAR(20) NOT NULL,
    failed_logins INTEGER NOT NULL DEFAULT 0,
    locked_until TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE courses (
    id UUID PRIMARY KEY,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(160) NOT NULL,
    term VARCHAR(40) NOT NULL,
    batch_label VARCHAR(40) NOT NULL,
    owner_teacher_id UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_courses_owner ON courses(owner_teacher_id);

CREATE TABLE course_teachers (
    course_id UUID NOT NULL REFERENCES courses(id),
    teacher_id UUID NOT NULL REFERENCES users(id),
    PRIMARY KEY (course_id, teacher_id)
);

CREATE TABLE roster_entries (
    id UUID PRIMARY KEY,
    course_id UUID NOT NULL REFERENCES courses(id),
    roll_no VARCHAR(40) NOT NULL,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(180) NOT NULL,
    activation_code_hash VARCHAR(128) NOT NULL,
    activation_expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    activated_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT uq_roster_course_roll UNIQUE (course_id, roll_no)
);

CREATE INDEX idx_roster_course ON roster_entries(course_id);
CREATE INDEX idx_roster_roll ON roster_entries(roll_no);

CREATE TABLE enrollments (
    id UUID PRIMARY KEY,
    course_id UUID NOT NULL REFERENCES courses(id),
    student_id UUID NOT NULL REFERENCES users(id),
    enrolled_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_enrollments_course_student UNIQUE (course_id, student_id)
);

CREATE INDEX idx_enrollments_course ON enrollments(course_id);
CREATE INDEX idx_enrollments_student ON enrollments(student_id);

CREATE TABLE rooms (
    id UUID PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    building VARCHAR(100) NOT NULL,
    center_lat DOUBLE PRECISION NOT NULL,
    center_lng DOUBLE PRECISION NOT NULL,
    radius_m DOUBLE PRECISION NOT NULL,
    calibrated_at TIMESTAMP WITH TIME ZONE,
    wifi_baseline_json TEXT NOT NULL
);

CREATE TABLE timetable_slots (
    id UUID PRIMARY KEY,
    course_id UUID NOT NULL REFERENCES courses(id),
    day_of_week VARCHAR(16) NOT NULL,
    start_time VARCHAR(8) NOT NULL,
    end_time VARCHAR(8) NOT NULL,
    room_id UUID REFERENCES rooms(id)
);

CREATE INDEX idx_timetable_course ON timetable_slots(course_id);

CREATE TABLE class_sessions (
    id UUID PRIMARY KEY,
    course_id UUID NOT NULL REFERENCES courses(id),
    teacher_id UUID NOT NULL REFERENCES users(id),
    room_id UUID REFERENCES rooms(id),
    ad_hoc BOOLEAN NOT NULL,
    status VARCHAR(20) NOT NULL,
    otp_mode VARCHAR(16) NOT NULL,
    otp_step_seconds INTEGER NOT NULL,
    secret_enc TEXT NOT NULL,
    static_code_hash VARCHAR(128),
    anchor_lat DOUBLE PRECISION NOT NULL,
    anchor_lng DOUBLE PRECISION NOT NULL,
    anchor_accuracy_m DOUBLE PRECISION NOT NULL,
    wifi_baseline_json TEXT NOT NULL,
    ble_enabled BOOLEAN NOT NULL,
    security_level VARCHAR(16) NOT NULL,
    security_mode VARCHAR(16) NOT NULL,
    radius_m DOUBLE PRECISION NOT NULL,
    opened_at TIMESTAMP WITH TIME ZONE NOT NULL,
    closes_at TIMESTAMP WITH TIME ZONE NOT NULL,
    late_after TIMESTAMP WITH TIME ZONE NOT NULL,
    closed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_sessions_course ON class_sessions(course_id);
CREATE INDEX idx_sessions_status_closes ON class_sessions(status, closes_at);

CREATE TABLE attendance_records (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES class_sessions(id),
    student_id UUID NOT NULL REFERENCES users(id),
    status VARCHAR(24) NOT NULL,
    source VARCHAR(24) NOT NULL,
    risk_score INTEGER NOT NULL,
    evidence_summary TEXT NOT NULL,
    reason_codes TEXT NOT NULL,
    marked_at TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_by UUID REFERENCES users(id),
    decision_note VARCHAR(500),
    CONSTRAINT uq_attendance_session_student UNIQUE (session_id, student_id)
);

CREATE INDEX idx_records_session ON attendance_records(session_id);
CREATE INDEX idx_records_student_session ON attendance_records(student_id, session_id);

CREATE TABLE attendance_attempts (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES class_sessions(id),
    student_id UUID NOT NULL REFERENCES users(id),
    outcome VARCHAR(24) NOT NULL,
    reason_codes TEXT NOT NULL,
    risk_score INTEGER NOT NULL,
    ip_hash VARCHAR(128) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_attempts_session_student ON attendance_attempts(session_id, student_id);
CREATE INDEX idx_attempts_ip_created ON attendance_attempts(ip_hash, created_at);

CREATE TABLE attempt_location_samples (
    attempt_id UUID PRIMARY KEY REFERENCES attendance_attempts(id),
    raw_samples_json TEXT NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE challenges (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES class_sessions(id),
    student_id UUID NOT NULL REFERENCES users(id),
    nonce VARCHAR(128) NOT NULL,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_challenges_session_student ON challenges(session_id, student_id);
CREATE INDEX idx_challenges_expires ON challenges(expires_at);

CREATE TABLE device_bindings (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES users(id),
    public_key_der VARCHAR(1024) NOT NULL,
    key_id VARCHAR(128) NOT NULL,
    trust_level VARCHAR(20) NOT NULL,
    attestation_summary TEXT NOT NULL,
    device_model VARCHAR(120) NOT NULL,
    os_version VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL,
    bound_at TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_by UUID REFERENCES users(id)
);

CREATE INDEX idx_device_bindings_student ON device_bindings(student_id, status);

CREATE TABLE refresh_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    family_id UUID NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    device_key_id VARCHAR(128),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at TIMESTAMP WITH TIME ZONE,
    replaced_by_id UUID
);

CREATE INDEX idx_refresh_user ON refresh_tokens(user_id);
CREATE INDEX idx_refresh_family ON refresh_tokens(family_id);

CREATE TABLE audit_log (
    id BIGINT PRIMARY KEY,
    actor_id UUID,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    entity_id VARCHAR(80),
    metadata_json TEXT NOT NULL,
    ip_hash VARCHAR(128) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    prev_hash VARCHAR(64) NOT NULL,
    hash VARCHAR(64) NOT NULL
);

CREATE INDEX idx_audit_created_at ON audit_log(created_at);

CREATE TABLE system_settings (
    setting_key VARCHAR(100) PRIMARY KEY,
    setting_value VARCHAR(500) NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_by UUID
);
