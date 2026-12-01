CREATE SEQUENCE virtual_card_numbers;
CREATE TABLE cards (
 id UUID PRIMARY KEY, customer_id UUID NOT NULL, account_id UUID NOT NULL,
 card_number VARCHAR(40) NOT NULL UNIQUE, last4 CHAR(4) NOT NULL, holder_name VARCHAR(250) NOT NULL,
 status VARCHAR(20) NOT NULL CHECK(status IN ('ACTIVE','BLOCKED')), expires_on DATE NOT NULL, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX cards_customer ON cards(customer_id,created_at DESC);
CREATE TABLE card_payments (
 id UUID PRIMARY KEY, operation_id UUID NOT NULL UNIQUE, customer_id UUID NOT NULL, card_id UUID NOT NULL REFERENCES cards(id),
 account_id UUID NOT NULL, amount NUMERIC(19,2) NOT NULL CHECK(amount>0), currency CHAR(3) NOT NULL, merchant VARCHAR(200) NOT NULL,
 status VARCHAR(20) NOT NULL CHECK(status IN ('PROCESSING','COMPLETED','REJECTED')),
 transaction_id UUID, error_status INT, reject_reason VARCHAR(100), error_message TEXT,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CHECK(status<>'COMPLETED' OR transaction_id IS NOT NULL)
);
CREATE INDEX card_payments_card ON card_payments(card_id,created_at DESC);
