CREATE TABLE credit_products (
 id UUID PRIMARY KEY, code VARCHAR(40) NOT NULL UNIQUE, name VARCHAR(200) NOT NULL,
 annual_rate NUMERIC(10,4) NOT NULL CHECK(annual_rate>=0), min_amount NUMERIC(19,2) NOT NULL CHECK(min_amount>0),
 max_amount NUMERIC(19,2) NOT NULL CHECK(max_amount>=min_amount), min_term INT NOT NULL CHECK(min_term>0),
 max_term INT NOT NULL CHECK(max_term>=min_term AND max_term<=600), active BOOLEAN NOT NULL
);
INSERT INTO credit_products VALUES('10000000-0000-4000-8000-000000000001','CONSUMER','Потребительский',14,1000,100000,6,36,true);
CREATE TABLE credit_applications (
 id UUID PRIMARY KEY, customer_id UUID NOT NULL, product_id UUID NOT NULL REFERENCES credit_products(id),
 account_id UUID NOT NULL, amount NUMERIC(19,2) NOT NULL CHECK(amount>0), term_months INT NOT NULL,
 annual_rate NUMERIC(10,4) NOT NULL, product_name VARCHAR(200) NOT NULL,
 status VARCHAR(30) NOT NULL CHECK(status IN ('UNDER_REVIEW','DISBURSING','APPROVED','REJECTED','DISBURSEMENT_FAILED')),
 rejection_reason VARCHAR(100), error_status INT, error_message TEXT,
 disbursement_operation_id UUID UNIQUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CHECK(status NOT IN ('DISBURSING','APPROVED','DISBURSEMENT_FAILED') OR disbursement_operation_id IS NOT NULL)
);
CREATE UNIQUE INDEX one_open_application ON credit_applications(customer_id) WHERE status IN ('UNDER_REVIEW','DISBURSING');
CREATE TABLE loans (
 id UUID PRIMARY KEY, application_id UUID NOT NULL UNIQUE REFERENCES credit_applications(id), customer_id UUID NOT NULL,
 account_id UUID NOT NULL, principal NUMERIC(19,2) NOT NULL CHECK(principal>0), annual_rate NUMERIC(10,4) NOT NULL,
 term_months INT NOT NULL, monthly_payment NUMERIC(19,2) NOT NULL, remaining_debt NUMERIC(19,2) NOT NULL CHECK(remaining_debt>=0),
 status VARCHAR(20) NOT NULL CHECK(status IN ('ACTIVE','REPAID')), disbursement_transaction_id UUID NOT NULL,
 started_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX one_active_loan ON loans(customer_id) WHERE status='ACTIVE';
CREATE TABLE repayment_schedule (
 id UUID PRIMARY KEY, loan_id UUID NOT NULL REFERENCES loans(id), number INT NOT NULL, due_date DATE NOT NULL,
 principal_part NUMERIC(19,2) NOT NULL CHECK(principal_part>=0), interest_part NUMERIC(19,2) NOT NULL CHECK(interest_part>=0),
 total NUMERIC(19,2) NOT NULL CHECK(total>0), paid BOOLEAN NOT NULL DEFAULT false, UNIQUE(loan_id,number)
);
CREATE TABLE repayments (
 id UUID PRIMARY KEY, loan_id UUID NOT NULL REFERENCES loans(id), schedule_id UUID NOT NULL REFERENCES repayment_schedule(id),
 customer_id UUID NOT NULL, operation_id UUID NOT NULL UNIQUE, source_account_id UUID NOT NULL,
 amount NUMERIC(19,2) NOT NULL CHECK(amount>0), status VARCHAR(20) NOT NULL CHECK(status IN ('PROCESSING','COMPLETED','REJECTED')),
 transaction_id UUID, error_status INT, reject_reason VARCHAR(100), error_message TEXT,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), CHECK(status<>'COMPLETED' OR transaction_id IS NOT NULL)
);
CREATE UNIQUE INDEX one_reserved_installment ON repayments(schedule_id) WHERE status IN ('PROCESSING','COMPLETED');
CREATE UNIQUE INDEX one_processing_repayment ON repayments(loan_id) WHERE status='PROCESSING';
CREATE INDEX applications_customer ON credit_applications(customer_id,created_at DESC);
CREATE INDEX loans_customer ON loans(customer_id);
