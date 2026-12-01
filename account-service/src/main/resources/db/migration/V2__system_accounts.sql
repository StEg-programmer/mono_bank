-- Служебные счета банка:
--   SYS-CASH-*     касса: отсюда приходят пополнения
--   SYS-MERCHANT-* сюда уходят оплаты картой
--   SYS-CREDIT-MDL отсюда выдаются кредиты и сюда возвращаются погашения
INSERT INTO accounts (id, customer_id, account_number, currency, balance, type, status, created_at) VALUES
    (gen_random_uuid(), NULL, 'SYS-CASH-MDL',     'MDL', 1000000000, 'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-CASH-EUR',     'EUR', 1000000000, 'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-CASH-USD',     'USD', 1000000000, 'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-MERCHANT-MDL', 'MDL', 0,          'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-MERCHANT-EUR', 'EUR', 0,          'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-MERCHANT-USD', 'USD', 0,          'SYSTEM', 'ACTIVE', now()),
    (gen_random_uuid(), NULL, 'SYS-CREDIT-MDL',   'MDL', 1000000000, 'SYSTEM', 'ACTIVE', now());
