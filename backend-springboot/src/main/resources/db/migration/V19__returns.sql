-- Devoluciones de pedidos pagados en efectivo: el comercio reintegra directamente

CREATE TABLE order_returns (
    id                UUID PRIMARY KEY,
    number            BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id          UUID         NOT NULL REFERENCES orders (id),
    customer_id       UUID         NOT NULL REFERENCES users (id),
    merchant_id       UUID         NOT NULL REFERENCES users (id),
    reason            VARCHAR(16)  NOT NULL CHECK (reason IN ('RETRACT', 'DEFECTIVE', 'WRONG_ITEM', 'MISSING_ITEM')),
    detail            VARCHAR(500) NOT NULL,
    status            VARCHAR(10)  NOT NULL CHECK (status IN (
                          'REQUESTED', 'ACCEPTED', 'REJECTED', 'REFUNDED', 'CONFIRMED', 'DISPUTED', 'CANCELLED')),
    amount_cop        INTEGER      NOT NULL CHECK (amount_cop > 0),
    -- Parte del valor que corresponde a productos: sobre ella se calculo la comision
    items_cop         INTEGER      NOT NULL CHECK (items_cop > 0),
    response          VARCHAR(300),
    refund_method     VARCHAR(16)  CHECK (refund_method IN ('BANK_TRANSFER', 'NEQUI', 'CASH')),
    refund_reference  VARCHAR(80),
    respond_due_at    TIMESTAMPTZ  NOT NULL,
    refund_due_at     TIMESTAMPTZ  NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL,
    updated_at        TIMESTAMPTZ  NOT NULL,
    version           BIGINT       NOT NULL DEFAULT 0
);
CREATE INDEX idx_order_returns_order ON order_returns (order_id);
CREATE INDEX idx_order_returns_merchant ON order_returns (merchant_id, created_at DESC);
-- Una sola solicitud en tramite por pedido
CREATE UNIQUE INDEX order_returns_one_open ON order_returns (order_id)
    WHERE status IN ('REQUESTED', 'ACCEPTED', 'REFUNDED');

CREATE TABLE order_return_items (
    id            UUID PRIMARY KEY,
    return_id     UUID         NOT NULL REFERENCES order_returns (id),
    order_item_id UUID         NOT NULL REFERENCES order_items (id),
    name          VARCHAR(120) NOT NULL,
    quantity      INTEGER      NOT NULL CHECK (quantity > 0),
    amount_cop    INTEGER      NOT NULL CHECK (amount_cop >= 0)
);
CREATE INDEX idx_order_return_items_return ON order_return_items (return_id);

CREATE TABLE order_return_events (
    id         UUID PRIMARY KEY,
    sequence   BIGINT GENERATED ALWAYS AS IDENTITY,
    return_id  UUID        NOT NULL REFERENCES order_returns (id),
    status     VARCHAR(10) NOT NULL,
    actor_id   UUID        NOT NULL,
    note       VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_order_return_events_return ON order_return_events (return_id, sequence);
CREATE TRIGGER order_return_events_no_change BEFORE UPDATE OR DELETE ON order_return_events
    FOR EACH ROW EXECUTE FUNCTION forbid_history_changes();

-- La devolucion confirmada abona al comercio la comision cobrada sobre lo devuelto
ALTER TABLE ledger_entries DROP CONSTRAINT ledger_entries_kind_check;
ALTER TABLE ledger_entries ADD CONSTRAINT ledger_entries_kind_check
    CHECK (kind IN ('COMMISSION', 'PAYMENT', 'ADJUSTMENT', 'REVERSAL', 'RETURN'));
