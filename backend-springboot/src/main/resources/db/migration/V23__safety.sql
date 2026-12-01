-- Boton SOS: contactos de confianza y alertas con ubicacion en vivo

CREATE TABLE emergency_contacts (
    id         UUID PRIMARY KEY,
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name       VARCHAR(80) NOT NULL,
    phone      VARCHAR(16) NOT NULL,
    email      VARCHAR(254),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT emergency_contacts_once UNIQUE (user_id, phone)
);

CREATE TABLE sos_alerts (
    id              UUID PRIMARY KEY,
    user_id         UUID        NOT NULL REFERENCES users (id),
    status          VARCHAR(10) NOT NULL CHECK (status IN ('ACTIVE', 'SAFE', 'ATTENDED', 'EXPIRED')),
    started_at      TIMESTAMPTZ NOT NULL,
    ended_at        TIMESTAMPTZ,
    ended_by        VARCHAR(10) CHECK (ended_by IN ('USER', 'CONTACT', 'STAFF', 'SYSTEM')),
    closing_note    VARCHAR(300),
    -- Solo la ultima posicion: no se guarda el recorrido
    latitude        DOUBLE PRECISION CHECK (latitude BETWEEN -90 AND 90),
    longitude       DOUBLE PRECISION CHECK (longitude BETWEEN -180 AND 180),
    accuracy_m      INTEGER CHECK (accuracy_m >= 0),
    located_at      TIMESTAMPTZ,
    -- Un contacto vio la alerta y dijo que va a ayudar
    acknowledged_at TIMESTAMPTZ,
    version         BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT sos_alerts_location CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT sos_alerts_closed CHECK ((status = 'ACTIVE') = (ended_at IS NULL))
);
-- Una sola alerta activa por persona
CREATE UNIQUE INDEX sos_alerts_one_active ON sos_alerts (user_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_sos_alerts_user ON sos_alerts (user_id, started_at DESC);
CREATE INDEX idx_sos_alerts_status ON sos_alerts (status, started_at);
