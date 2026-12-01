-- Справочник валют и история курсов. Курс = сколько единиц quote дают за 1 base.
CREATE TABLE currencies (
    code   VARCHAR(3)   PRIMARY KEY,
    name   VARCHAR(80)  NOT NULL,
    active BOOLEAN      NOT NULL DEFAULT TRUE
);

CREATE TABLE exchange_rates (
    id             UUID          PRIMARY KEY,
    base_currency  VARCHAR(3)    NOT NULL REFERENCES currencies(code),
    quote_currency VARCHAR(3)    NOT NULL REFERENCES currencies(code),
    rate           NUMERIC(19,8) NOT NULL CHECK (rate > 0),
    created_at     TIMESTAMPTZ   NOT NULL,
    CHECK (base_currency <> quote_currency)
);

-- Текущий курс пары = самая свежая строка
CREATE INDEX idx_rates_pair ON exchange_rates(base_currency, quote_currency, created_at DESC);
