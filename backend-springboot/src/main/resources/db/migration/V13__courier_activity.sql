-- Tiempo de servicio de los domiciliarios (Ley 2466 de 2025, articulos 27 y 28)
-- y solicitudes de revision humana (articulo 30)

-- Un periodo va desde que se toma un pedido hasta que se entrega, falla, se cancela o se suelta
CREATE TABLE courier_service_periods (
    id         UUID PRIMARY KEY,
    courier_id UUID        NOT NULL REFERENCES users (id),
    order_id   UUID        NOT NULL REFERENCES orders (id),
    started_at TIMESTAMPTZ NOT NULL,
    ended_at   TIMESTAMPTZ,
    outcome    VARCHAR(10) CHECK (outcome IN ('DELIVERED', 'FAILED', 'CANCELLED', 'RELEASED')),
    CONSTRAINT service_periods_closed CHECK ((ended_at IS NULL) = (outcome IS NULL)),
    CONSTRAINT service_periods_order CHECK (ended_at >= started_at)
);
CREATE INDEX idx_service_periods_courier ON courier_service_periods (courier_id, started_at);
CREATE INDEX idx_service_periods_started ON courier_service_periods (started_at);
CREATE UNIQUE INDEX service_periods_one_open ON courier_service_periods (order_id) WHERE ended_at IS NULL;

-- Un periodo cerrado es un registro: no se corrige ni se borra
CREATE FUNCTION protect_service_period() RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP <> 'UPDATE' OR OLD.ended_at IS NOT NULL
        OR (NEW.id, NEW.courier_id, NEW.order_id, NEW.started_at)
            IS DISTINCT FROM (OLD.id, OLD.courier_id, OLD.order_id, OLD.started_at) THEN
        RAISE EXCEPTION 'El registro de servicio no se puede modificar ni borrar';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER service_periods_protected BEFORE UPDATE OR DELETE ON courier_service_periods
    FOR EACH ROW EXECUTE FUNCTION protect_service_period();
CREATE TRIGGER service_periods_no_truncate BEFORE TRUNCATE ON courier_service_periods
    FOR EACH STATEMENT EXECUTE FUNCTION forbid_history_changes();

ALTER TABLE support_tickets DROP CONSTRAINT support_tickets_category_check;
ALTER TABLE support_tickets ADD CONSTRAINT support_tickets_category_check CHECK (category IN (
    'ORDER_PROBLEM', 'DELIVERY_FAILED', 'PAYMENT', 'ACCOUNT', 'OTHER', 'PERSONAL_DATA', 'DECISION_REVIEW'));
