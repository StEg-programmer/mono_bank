-- Keep the original V1 checksum. New attempts freeze the schedule date before Account.
ALTER TABLE credit_applications ADD COLUMN disbursement_started_at TIMESTAMPTZ;
UPDATE credit_applications application
SET disbursement_started_at = COALESCE(
    (SELECT loan.started_at FROM loans loan WHERE loan.application_id = application.id),
    application.created_at)
WHERE application.status IN ('DISBURSING', 'APPROVED', 'DISBURSEMENT_FAILED');
ALTER TABLE credit_applications ADD CONSTRAINT disbursement_has_start
CHECK (status NOT IN ('DISBURSING', 'APPROVED', 'DISBURSEMENT_FAILED')
       OR disbursement_started_at IS NOT NULL);
