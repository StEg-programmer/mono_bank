-- Учётные записи: логин, хеш пароля, роль. Профиль клиента хранится в Customer.
CREATE TABLE users (
    id            UUID          PRIMARY KEY,
    email         VARCHAR(254)  NOT NULL UNIQUE,     -- всегда в нижнем регистре
    password_hash VARCHAR(100)  NOT NULL,            -- BCrypt, исходный пароль не храним
    role          VARCHAR(20)   NOT NULL,            -- CUSTOMER или EMPLOYEE
    customer_id   UUID,                              -- NULL у сотрудника
    created_at    TIMESTAMPTZ   NOT NULL
);
