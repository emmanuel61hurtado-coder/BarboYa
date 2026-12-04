-- Segundo factor (TOTP, RFC 6238)

ALTER TABLE users
    -- Cifrado con la clave de datos; nunca en claro
    ADD COLUMN mfa_secret     VARCHAR(200),
    ADD COLUMN mfa_enabled_at TIMESTAMPTZ,
    -- Ultimo intervalo aceptado: un codigo no sirve dos veces
    ADD COLUMN mfa_last_step  BIGINT;

CREATE TABLE mfa_recovery_codes (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    code_hash  VARCHAR(64) NOT NULL,
    used_at    TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_mfa_recovery_codes_user ON mfa_recovery_codes (user_id);
