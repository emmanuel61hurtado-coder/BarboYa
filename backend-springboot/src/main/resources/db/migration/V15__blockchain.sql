-- Cola de constancias hacia la cadena de bloques. Solo resumenes: ningun dato personal

CREATE TABLE chain_anchors (
    id          UUID PRIMARY KEY,
    sequence    BIGINT GENERATED ALWAYS AS IDENTITY,
    kind        VARCHAR(20) NOT NULL CHECK (kind IN ('ORDER_DELIVERED', 'RATING', 'RATING_VISIBILITY')),
    subject_id  UUID        NOT NULL,
    ref_hash    VARCHAR(66) NOT NULL,
    data_hash   VARCHAR(66),
    stars       INTEGER CHECK (stars BETWEEN 1 AND 5),
    counted     BOOLEAN,
    status      VARCHAR(10) NOT NULL CHECK (status IN ('PENDING', 'SENT', 'CONFIRMED', 'FAILED')),
    tx_hash     VARCHAR(66),
    attempts    INTEGER     NOT NULL DEFAULT 0,
    last_error  VARCHAR(300),
    created_at  TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    version     BIGINT      NOT NULL DEFAULT 0
);
-- Una constancia por pedido y por calificacion
CREATE UNIQUE INDEX chain_anchors_once ON chain_anchors (kind, ref_hash) WHERE kind <> 'RATING_VISIBILITY';
CREATE INDEX idx_chain_anchors_queue ON chain_anchors (status, sequence);
