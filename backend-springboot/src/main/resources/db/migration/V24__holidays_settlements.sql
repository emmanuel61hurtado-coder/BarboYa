-- Festivos en los horarios, reparto por reputacion y dinero de entregas fallidas

ALTER TABLE businesses ADD COLUMN closed_on_holidays BOOLEAN NOT NULL DEFAULT FALSE;

-- Desde cuando se ofrece a los domiciliarios
ALTER TABLE orders ADD COLUMN offered_at TIMESTAMPTZ;

-- Lo que el comercio debe devolver al domiciliario que le pago un pedido que no se entrego
CREATE TABLE courier_settlements (
    id          UUID PRIMARY KEY,
    order_id    UUID        NOT NULL UNIQUE REFERENCES orders (id),
    courier_id  UUID        NOT NULL REFERENCES users (id),
    merchant_id UUID        NOT NULL REFERENCES users (id),
    amount_cop  INTEGER     NOT NULL CHECK (amount_cop > 0),
    status      VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'PAID', 'CONFIRMED', 'DISPUTED')),
    method      VARCHAR(16) CHECK (method IN ('BANK_TRANSFER', 'NEQUI', 'CASH')),
    reference   VARCHAR(80),
    note        VARCHAR(300),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0
);
CREATE INDEX idx_courier_settlements_courier ON courier_settlements (courier_id, created_at DESC);
CREATE INDEX idx_courier_settlements_merchant ON courier_settlements (merchant_id, created_at DESC);

CREATE TABLE courier_settlement_events (
    id            UUID PRIMARY KEY,
    settlement_id UUID        NOT NULL REFERENCES courier_settlements (id),
    status        VARCHAR(10) NOT NULL,
    actor_id      UUID,
    note          VARCHAR(500),
    created_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_courier_settlement_events ON courier_settlement_events (settlement_id);
CREATE TRIGGER courier_settlement_events_no_change BEFORE UPDATE OR DELETE ON courier_settlement_events
    FOR EACH ROW EXECUTE FUNCTION forbid_history_changes();
