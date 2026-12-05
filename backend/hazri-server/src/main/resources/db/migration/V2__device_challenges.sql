-- Device binding challenges and attested security metadata columns

CREATE TABLE device_challenges (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES users(id),
    nonce VARCHAR(128) NOT NULL,
    issued_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    consumed_at TIMESTAMP WITH TIME ZONE
);

CREATE INDEX idx_device_challenges_student ON device_challenges(student_id, issued_at);

ALTER TABLE device_bindings ADD COLUMN strong_biometric BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE device_bindings ADD COLUMN credential_fallback BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE device_bindings ADD COLUMN os_patch_expired BOOLEAN NOT NULL DEFAULT FALSE;
