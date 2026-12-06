-- Optional Teacher TOTP 2FA columns (active only when hazri.features.teacher-totp-enabled=true)

ALTER TABLE users ADD COLUMN totp_secret_enc VARCHAR(255);
ALTER TABLE users ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE;
