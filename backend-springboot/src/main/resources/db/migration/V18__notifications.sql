-- Avisos dentro de la aplicacion y suscripciones para recibirlos con ella cerrada

CREATE TABLE notifications (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title      VARCHAR(120) NOT NULL,
    body       VARCHAR(300) NOT NULL,
    url        VARCHAR(200) NOT NULL,
    -- Un aviso nuevo del mismo asunto reemplaza al que no se ha leido
    tag        VARCHAR(60)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL,
    read_at    TIMESTAMPTZ
);
CREATE INDEX idx_notifications_user ON notifications (user_id, created_at DESC);

CREATE TABLE push_subscriptions (
    id         UUID PRIMARY KEY,
    user_id    UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    -- Cerrar esa sesion deja de enviar avisos a ese dispositivo
    session_id UUID         NOT NULL,
    endpoint   VARCHAR(700) NOT NULL UNIQUE,
    p256dh     VARCHAR(100) NOT NULL,
    auth       VARCHAR(40)  NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_push_subscriptions_user ON push_subscriptions (user_id);
