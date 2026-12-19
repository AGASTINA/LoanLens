USE newgen_mini_los;

-- Illustrative records only. The guard prevents accidental duplicate seed data.
DROP PROCEDURE IF EXISTS seed_sample_data;
DELIMITER $$
CREATE PROCEDURE seed_sample_data()
BEGIN
    DECLARE v_customer_one BIGINT UNSIGNED;
    DECLARE v_customer_two BIGINT UNSIGNED;
    DECLARE v_customer_three BIGINT UNSIGNED;
    DECLARE v_application_one BIGINT UNSIGNED;
    DECLARE v_application_two BIGINT UNSIGNED;
    DECLARE v_application_three BIGINT UNSIGNED;
    DECLARE v_application_four BIGINT UNSIGNED;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        RESIGNAL;
    END;

    START TRANSACTION;

    IF EXISTS (
        SELECT 1
        FROM customer
        WHERE mobile IN ('0000000001', '0000000002', '0000000003')
    ) OR EXISTS (
        SELECT 1
        FROM loan_application
        WHERE application_number IN (
            'SAMPLE-APP-0001',
            'SAMPLE-APP-0002',
            'SAMPLE-APP-0003',
            'SAMPLE-APP-0004'
        )
    ) OR EXISTS (
        SELECT 1
        FROM disbursement
        WHERE reference = 'SAMPLE-DISB-0001'
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Sample data already exists; seed was not applied';
    END IF;

INSERT INTO customer (name, date_of_birth, mobile, address, kyc_details)
VALUES (
    'Sample Applicant One',
    '1994-06-15',
    '0000000001',
    'Illustrative address - replace with captured customer address',
    'Illustrative KYC details - format not specified by assignment'
);
SET v_customer_one = LAST_INSERT_ID();

INSERT INTO customer (name, date_of_birth, mobile, address, kyc_details)
VALUES (
    'Sample Applicant Two',
    '1988-02-20',
    '0000000002',
    'Illustrative address - replace with captured customer address',
    'Illustrative KYC details - format not specified by assignment'
);
SET v_customer_two = LAST_INSERT_ID();

INSERT INTO customer (name, date_of_birth, mobile, address, kyc_details)
VALUES (
    'Sample Applicant Three',
    '2000-09-10',
    '0000000003',
    NULL,
    NULL
);
SET v_customer_three = LAST_INSERT_ID();

INSERT INTO loan_application (
    application_number, customer_id, product, branch_code, branch_name,
    requested_amount, tenure_months, monthly_income, existing_monthly_obligations,
    annual_interest_rate, proposed_emi, foir_percentage, eligible,
    eligibility_reasons, status, submitted_at
)
VALUES (
    'SAMPLE-APP-0001', v_customer_one, 'PERSONAL', 'BR001', 'Sample Branch',
    100000.00, 12, 30000.00, 5000.00,
    12.00, 8884.88, 46.2829, TRUE,
    JSON_ARRAY(), 'DRAFT', NULL
);
SET v_application_one = LAST_INSERT_ID();

INSERT INTO loan_application (
    application_number, customer_id, product, branch_code, branch_name,
    requested_amount, tenure_months, monthly_income, existing_monthly_obligations,
    annual_interest_rate, proposed_emi, foir_percentage, eligible,
    eligibility_reasons, status, submitted_at, decision_reason
)
VALUES (
    'SAMPLE-APP-0002', v_customer_one, 'PERSONAL', 'BR001', 'Sample Branch',
    100000.00, 12, 30000.00, 7000.00,
    12.00, 8884.88, 52.9496, FALSE,
    JSON_ARRAY('FOIR exceeds 50 percent (illustrative)'), 'DRAFT',
    NULL, NULL
);
SET v_application_two = LAST_INSERT_ID();

INSERT INTO loan_application (
    application_number, customer_id, product, branch_code, branch_name,
    requested_amount, tenure_months, monthly_income, existing_monthly_obligations,
    annual_interest_rate, proposed_emi, foir_percentage, eligible,
    eligibility_reasons, status, submitted_at, decided_at, reviewer_code
)
VALUES (
    'SAMPLE-APP-0003', v_customer_two, 'PERSONAL', 'BR002', 'Second Sample Branch',
    200000.00, 24, 50000.00, 3000.00,
    12.00, 9414.69, 24.8294, TRUE,
    JSON_ARRAY(), 'DRAFT', NULL, NULL, NULL
);
SET v_application_three = LAST_INSERT_ID();

INSERT INTO loan_application (
    application_number, customer_id, product, branch_code, branch_name,
    requested_amount, tenure_months, monthly_income, existing_monthly_obligations,
    status
)
VALUES (
    'SAMPLE-APP-0004', v_customer_three, 'EDUCATION', 'BR003', 'Third Sample Branch',
    250000.00, 36, 25000.00, 0.00,
    'DRAFT'
);
SET v_application_four = LAST_INSERT_ID();

UPDATE loan_application
   SET status = 'UNDER_REVIEW',
       submitted_at = DATE_SUB(CURRENT_TIMESTAMP, INTERVAL 3 DAY)
 WHERE application_id = v_application_one;
UPDATE loan_application
   SET status = 'REJECTED',
       submitted_at = CURRENT_TIMESTAMP,
       decision_reason = 'Illustrative eligibility rejection'
 WHERE application_id = v_application_two;
UPDATE loan_application
   SET status = 'UNDER_REVIEW',
       submitted_at = CURRENT_TIMESTAMP
 WHERE application_id = v_application_three;
UPDATE loan_application
   SET status = 'APPROVED',
       decided_at = CURRENT_TIMESTAMP,
       reviewer_code = 'SAMPLE-REVIEWER'
 WHERE application_id = v_application_three;
INSERT INTO disbursement (application_id, reference, amount, disbursed_at)
VALUES (v_application_three, 'SAMPLE-DISB-0001', 200000.00, CURRENT_TIMESTAMP);
UPDATE loan_application
   SET status = 'DISBURSED'
 WHERE application_id = v_application_three;

INSERT INTO application_history (
    application_id, action, old_status, new_status, performed_by, remarks
)
VALUES
    (v_application_one, 'SUBMISSION', 'DRAFT', 'UNDER_REVIEW', 'SAMPLE-USER',
     'Illustrative worked EMI/FOIR example'),
    (v_application_two, 'ELIGIBILITY_REJECTION', 'DRAFT', 'REJECTED', 'SAMPLE-USER',
     'Illustrative FOIR above 50 percent'),
    (v_application_four, 'APPLICATION_CREATED', NULL, 'DRAFT', 'SAMPLE-USER',
     'Illustrative draft application');
INSERT INTO application_history (
    application_id, action, old_status, new_status, performed_by, remarks
)
VALUES
    (v_application_three, 'SUBMISSION', 'DRAFT', 'UNDER_REVIEW', 'SAMPLE-USER',
     'Illustrative disbursed application'),
    (v_application_three, 'REVIEW_APPROVAL', 'UNDER_REVIEW', 'APPROVED', 'SAMPLE-REVIEWER',
     'Illustrative approval'),
    (v_application_three, 'DISBURSEMENT', 'APPROVED', 'DISBURSED', 'SAMPLE-USER',
     'Illustrative disbursement record');

INSERT INTO ng_core_banking (
    customer_id, application_id, customer_name, address, date_of_birth,
    kyc_details, approved_amount, disbursed_amount, disbursed_date
)
SELECT
    c.customer_id, la.application_id, c.name, c.address, c.date_of_birth,
    c.kyc_details, la.requested_amount, d.amount, d.disbursed_at
FROM loan_application la
JOIN customer c ON c.customer_id = la.customer_id
JOIN disbursement d ON d.application_id = la.application_id
WHERE la.application_id = v_application_three;

COMMIT;
END$$
DELIMITER ;

CALL seed_sample_data();
DROP PROCEDURE seed_sample_data;
