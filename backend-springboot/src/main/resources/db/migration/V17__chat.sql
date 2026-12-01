-- Mensajes entre quienes participan en un pedido

CREATE TABLE chat_messages (
    id             UUID PRIMARY KEY,
    sequence       BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id       UUID         NOT NULL REFERENCES orders (id),
    sender_id      UUID         NOT NULL REFERENCES users (id),
    -- Quien estaba en ese lugar al enviarse: un domiciliario nuevo no ve lo anterior
    recipient_id   UUID         NOT NULL REFERENCES users (id),
    sender_party   VARCHAR(10)  NOT NULL CHECK (sender_party IN ('CUSTOMER', 'BUSINESS', 'COURIER')),
    recipient_party VARCHAR(10) NOT NULL CHECK (recipient_party IN ('CUSTOMER', 'BUSINESS', 'COURIER')),
    body           VARCHAR(500) NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    read_at        TIMESTAMPTZ,
    CHECK (sender_party <> recipient_party)
);
CREATE INDEX idx_chat_messages_order ON chat_messages (order_id, sequence);
CREATE INDEX idx_chat_messages_unread ON chat_messages (recipient_id) WHERE read_at IS NULL;
CREATE INDEX idx_chat_messages_sender ON chat_messages (sender_id, created_at);

-- Lo dicho no se reescribe: solo puede marcarse como leido, una vez
CREATE FUNCTION forbid_chat_changes() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'UPDATE' AND OLD.read_at IS NULL
        AND (to_jsonb(NEW) - 'read_at') = (to_jsonb(OLD) - 'read_at') THEN
        RETURN NEW;
    END IF;
    RAISE EXCEPTION 'chat_messages no se modifica';
END;
$$;
CREATE TRIGGER chat_messages_immutable BEFORE UPDATE OR DELETE ON chat_messages
    FOR EACH ROW EXECUTE FUNCTION forbid_chat_changes();
