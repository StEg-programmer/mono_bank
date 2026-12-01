-- Счета и журнал операций. Деньги меняет ТОЛЬКО этот сервис.
CREATE TABLE accounts (
    id             UUID          PRIMARY KEY,
    customer_id    UUID,                                    -- NULL только у системных счетов
    account_number VARCHAR(34)   NOT NULL UNIQUE,
    currency       VARCHAR(3)    NOT NULL,
    balance        NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (balance >= 0),   -- баланс не уйдёт в минус даже при ошибке в коде
    type           VARCHAR(20)   NOT NULL,                  -- CURRENT (клиентский) или SYSTEM (служебный банка)
    status         VARCHAR(20)   NOT NULL,                  -- ACTIVE, BLOCKED, CLOSED
    created_at     TIMESTAMPTZ   NOT NULL,
    CHECK ((type = 'SYSTEM' AND customer_id IS NULL) OR (type = 'CURRENT' AND customer_id IS NOT NULL))
);

CREATE INDEX idx_accounts_customer ON accounts(customer_id);

-- Каждая операция — движение денег с одного счёта на другой. Записи не меняются и не удаляются.
CREATE TABLE transactions (
    id                    UUID          PRIMARY KEY,
    operation_id          UUID          NOT NULL UNIQUE,    -- ключ повтора: второй раз деньги не двигаются
    type                  VARCHAR(30)   NOT NULL,
    initiator_customer_id UUID,                             -- кто запустил (NULL у системных операций)
    source_account_id     UUID          NOT NULL REFERENCES accounts(id),
    target_account_id     UUID          NOT NULL REFERENCES accounts(id),
    amount                NUMERIC(19,2) NOT NULL CHECK (amount > 0),         -- списано с source
    currency              VARCHAR(3)    NOT NULL,
    target_amount         NUMERIC(19,2) NOT NULL CHECK (target_amount > 0),  -- зачислено на target
    target_currency       VARCHAR(3)    NOT NULL,
    exchange_rate         NUMERIC(19,8),                    -- только у обмена
    description           VARCHAR(255),
    created_at            TIMESTAMPTZ   NOT NULL,
    CHECK (source_account_id <> target_account_id)
);

CREATE INDEX idx_tx_source ON transactions(source_account_id, created_at);
CREATE INDEX idx_tx_target ON transactions(target_account_id, created_at);
