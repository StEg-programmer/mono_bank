-- Профили клиентов. Создаётся при регистрации (Auth вызывает POST /internal/customers).
CREATE TABLE customers (
    id                  UUID          PRIMARY KEY,
    user_id             UUID          NOT NULL UNIQUE,              -- id пользователя в Auth
    first_name          VARCHAR(100)  NOT NULL,
    last_name           VARCHAR(100)  NOT NULL,
    email               VARCHAR(254)  NOT NULL,
    phone               VARCHAR(30)   NOT NULL,
    birth_date          DATE          NOT NULL,
    monthly_income      NUMERIC(19,2) NOT NULL DEFAULT 0 CHECK (monthly_income >= 0),
    employment_status   VARCHAR(20)   NOT NULL,                     -- EMPLOYED, SELF_EMPLOYED, STUDENT, UNEMPLOYED, RETIRED
    status              VARCHAR(20)   NOT NULL,                     -- ACTIVE, BLOCKED
    verification_status VARCHAR(20)   NOT NULL,                     -- UNVERIFIED, VERIFIED
    created_at          TIMESTAMPTZ   NOT NULL,
    updated_at          TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_customers_status ON customers(status);
