-- Pedidos programados

ALTER TABLE businesses ADD COLUMN scheduled_orders BOOLEAN NOT NULL DEFAULT FALSE;

-- scheduled_for: hora que eligio el cliente. respond_by: limite del comercio para responder
ALTER TABLE orders
    ADD COLUMN scheduled_for TIMESTAMPTZ,
    ADD COLUMN respond_by    TIMESTAMPTZ;

CREATE INDEX idx_orders_delivered ON orders (delivered_at) WHERE status = 'DELIVERED';
CREATE INDEX idx_orders_business_created ON orders (business_id, created_at);
