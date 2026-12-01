CREATE TABLE operation_limits (
 currency CHAR(3) PRIMARY KEY, single_limit NUMERIC(19,2) NOT NULL CHECK(single_limit>0),
 daily_limit NUMERIC(19,2) NOT NULL CHECK(daily_limit>=single_limit)
);
INSERT INTO operation_limits VALUES ('MDL',10000,20000),('EUR',500,1000),('USD',500,1000);
CREATE TABLE credit_policy (
 id INT PRIMARY KEY CHECK(id=1), min_age INT NOT NULL, max_age INT NOT NULL CHECK(max_age>=min_age),
 min_income NUMERIC(19,2) NOT NULL CHECK(min_income>=0), income_multiplier NUMERIC(10,2) NOT NULL CHECK(income_multiplier>0),
 max_amount NUMERIC(19,2) NOT NULL CHECK(max_amount>0), max_payment_share NUMERIC(6,4) NOT NULL CHECK(max_payment_share>0 AND max_payment_share<=1)
);
INSERT INTO credit_policy VALUES(1,18,65,3000,10,200000,0.40);
CREATE TABLE limit_calculations (
 id UUID PRIMARY KEY, customer_id UUID NOT NULL, amount NUMERIC(19,2) NOT NULL,
 term_months INT NOT NULL, annual_rate NUMERIC(10,4) NOT NULL, monthly_income NUMERIC(19,2) NOT NULL,
 age INT NOT NULL, employment_status VARCHAR(30) NOT NULL, max_amount NUMERIC(19,2) NOT NULL,
 monthly_payment NUMERIC(19,2) NOT NULL, allowed BOOLEAN NOT NULL, reasons TEXT NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX limit_calculations_customer ON limit_calculations(customer_id,created_at DESC);
