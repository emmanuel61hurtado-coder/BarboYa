-- Un solo precio por producto: se retiran las rebajas. Los pedidos conservan en
-- order_items lo que se cobro

ALTER TABLE products
    DROP COLUMN promo_price_cop,
    DROP COLUMN promo_starts_on,
    DROP COLUMN promo_ends_on;
