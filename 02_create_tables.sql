-- Bootstrap only: run against a fresh schema. This intentionally fails if tables
-- already exist rather than silently accepting a stale schema definition.
USE newgen_mini_los;

CREATE TABLE customer (
    customer_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    name VARCHAR(150) NOT NULL,
    date_of_birth DATE NOT NULL,
    mobile VARCHAR(10) NOT NULL,
    address TEXT NULL,
    kyc_details TEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (customer_id)
) ENGINE = InnoDB;

CREATE TABLE loan_application (
    application_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    application_number VARCHAR(30) NOT NULL,
    customer_id BIGINT UNSIGNED NOT NULL,
    product VARCHAR(20) NOT NULL,
    branch_code VARCHAR(30) NULL,
    branch_name VARCHAR(120) NULL,
    requested_amount DECIMAL(13,2) NOT NULL,
    tenure_months SMALLINT UNSIGNED NOT NULL,
    monthly_income DECIMAL(13,2) NOT NULL,
    existing_monthly_obligations DECIMAL(13,2) NOT NULL DEFAULT 0.00,
    annual_interest_rate DECIMAL(5,2) NULL,
    proposed_emi DECIMAL(13,2) NULL,
    foir_percentage DECIMAL(9,4) NULL,
    eligible BOOLEAN NULL,
    eligibility_reasons JSON NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at DATETIME NULL,
    decided_at DATETIME NULL,
    reviewer_code VARCHAR(50) NULL,
    decision_reason TEXT NULL,
    active_customer_id BIGINT UNSIGNED
        GENERATED ALWAYS AS (
            CASE
                WHEN status IN ('DRAFT', 'UNDER_REVIEW', 'APPROVED') THEN customer_id
                ELSE NULL
            END
        ) STORED,
    PRIMARY KEY (application_id)
) ENGINE = InnoDB;

CREATE TABLE disbursement (
    disbursement_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    application_id BIGINT UNSIGNED NOT NULL,
    reference VARCHAR(80) NOT NULL,
    amount DECIMAL(13,2) NOT NULL,
    disbursed_at DATETIME NOT NULL,
    PRIMARY KEY (disbursement_id)
) ENGINE = InnoDB;

CREATE TABLE application_history (
    history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    application_id BIGINT UNSIGNED NOT NULL,
    action VARCHAR(40) NOT NULL,
    old_status VARCHAR(24) NULL,
    new_status VARCHAR(24) NOT NULL,
    performed_by VARCHAR(50) NOT NULL,
    performed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    remarks TEXT NULL,
    PRIMARY KEY (history_id)
) ENGINE = InnoDB;

CREATE TABLE system_alert (
    alert_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    application_id BIGINT UNSIGNED NOT NULL,
    alert_type VARCHAR(40) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (alert_id)
) ENGINE = InnoDB;

CREATE TABLE utility_run (
    run_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    started_at DATETIME NOT NULL,
    completed_at DATETIME NULL,
    result VARCHAR(20) NOT NULL,
    applications_processed INT UNSIGNED NOT NULL DEFAULT 0,
    alerts_created INT UNSIGNED NOT NULL DEFAULT 0,
    error_message TEXT NULL,
    PRIMARY KEY (run_id)
) ENGINE = InnoDB;

CREATE TABLE ng_core_banking (
    core_banking_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    customer_id BIGINT UNSIGNED NOT NULL,
    application_id BIGINT UNSIGNED NOT NULL,
    customer_name VARCHAR(150) NOT NULL,
    address TEXT NULL,
    date_of_birth DATE NOT NULL,
    kyc_details TEXT NULL,
    approved_amount DECIMAL(13,2) NOT NULL,
    disbursed_amount DECIMAL(13,2) NOT NULL,
    disbursed_date DATETIME NOT NULL,
    pushed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (core_banking_id)
) ENGINE = InnoDB;
