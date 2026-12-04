-- Recargos de la tarifa del domiciliario. Una sola fila; todo empieza apagado

CREATE TABLE delivery_surcharges (
    id                 INTEGER     PRIMARY KEY CHECK (id = 1),
    night_percent      INTEGER     NOT NULL CHECK (night_percent BETWEEN 0 AND 50),
    -- Horas de Colombia; si inicio y fin se cruzan, el recargo pasa la medianoche
    night_from         INTEGER     NOT NULL CHECK (night_from BETWEEN 0 AND 23),
    night_to           INTEGER     NOT NULL CHECK (night_to BETWEEN 0 AND 23),
    demand_percent     INTEGER     NOT NULL CHECK (demand_percent BETWEEN 0 AND 50),
    demand_min_waiting INTEGER     NOT NULL CHECK (demand_min_waiting BETWEEN 1 AND 100),
    weather_percent    INTEGER     NOT NULL CHECK (weather_percent BETWEEN 0 AND 50),
    -- El recargo por clima se apaga solo
    weather_until      TIMESTAMPTZ,
    updated_at         TIMESTAMPTZ NOT NULL,
    version            BIGINT      NOT NULL DEFAULT 0
);

INSERT INTO delivery_surcharges VALUES (1, 0, 21, 5, 0, 3, 0, NULL, now(), 0);
