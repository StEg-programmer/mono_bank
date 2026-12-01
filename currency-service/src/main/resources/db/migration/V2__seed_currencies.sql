-- Начальные валюты и курсы. Обратный курс сам не считается: задаём обе стороны.
INSERT INTO currencies (code, name, active) VALUES
    ('MDL', 'Молдавский лей', TRUE),
    ('EUR', 'Евро',           TRUE),
    ('USD', 'Доллар США',     TRUE);

INSERT INTO exchange_rates (id, base_currency, quote_currency, rate, created_at) VALUES
    (gen_random_uuid(), 'MDL', 'EUR', 0.05200000, now()),
    (gen_random_uuid(), 'EUR', 'MDL', 19.20000000, now()),
    (gen_random_uuid(), 'MDL', 'USD', 0.05600000, now()),
    (gen_random_uuid(), 'USD', 'MDL', 17.80000000, now()),
    (gen_random_uuid(), 'EUR', 'USD', 1.08000000, now()),
    (gen_random_uuid(), 'USD', 'EUR', 0.92000000, now());
