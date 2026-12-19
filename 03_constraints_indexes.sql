-- Bootstrap only: run once after 02_create_tables.sql on a fresh schema.
-- MySQL does not support ADD CONSTRAINT IF NOT EXISTS for these constraints.
USE newgen_mini_los;

ALTER TABLE customer
    ADD CONSTRAINT uq_customer_mobile UNIQUE (mobile),
    ADD CONSTRAINT chk_customer_mobile_format
        CHECK (mobile REGEXP '^[0-9]{10}$'),
    ADD INDEX idx_customer_name (name);

ALTER TABLE loan_application
    ADD CONSTRAINT uq_application_number UNIQUE (application_number),
    ADD CONSTRAINT uq_one_active_application
        UNIQUE (active_customer_id, product),
    ADD CONSTRAINT fk_application_customer
        FOREIGN KEY (customer_id) REFERENCES customer (customer_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD CONSTRAINT chk_application_product
        CHECK (product IN ('PERSONAL', 'EDUCATION')),
    ADD CONSTRAINT chk_application_status
        CHECK (status IN ('DRAFT', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'DISBURSED', 'EXIT')),
    ADD CONSTRAINT chk_application_amount CHECK (requested_amount > 0),
    ADD CONSTRAINT chk_application_tenure CHECK (tenure_months > 0),
    ADD CONSTRAINT chk_application_income CHECK (monthly_income > 0),
    ADD CONSTRAINT chk_application_obligations CHECK (existing_monthly_obligations >= 0),
    ADD CONSTRAINT chk_application_rate
        CHECK (annual_interest_rate IS NULL OR annual_interest_rate > 0),
    ADD CONSTRAINT chk_application_emi
        CHECK (proposed_emi IS NULL OR proposed_emi > 0),
    ADD CONSTRAINT chk_application_foir
        CHECK (foir_percentage IS NULL OR foir_percentage >= 0),
    ADD INDEX idx_application_customer (customer_id),
    ADD INDEX idx_application_status_submitted (status, submitted_at),
    ADD INDEX idx_application_product_status (product, status),
    ADD INDEX idx_application_branch_product (branch_code, product);

ALTER TABLE disbursement
    ADD CONSTRAINT uq_disbursement_application UNIQUE (application_id),
    ADD CONSTRAINT uq_disbursement_reference UNIQUE (reference),
    ADD CONSTRAINT fk_disbursement_application
        FOREIGN KEY (application_id) REFERENCES loan_application (application_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD CONSTRAINT chk_disbursement_amount CHECK (amount > 0),
    ADD INDEX idx_disbursement_date (disbursed_at);

ALTER TABLE application_history
    ADD CONSTRAINT fk_history_application
        FOREIGN KEY (application_id) REFERENCES loan_application (application_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD INDEX idx_history_application_time (application_id, performed_at);

ALTER TABLE system_alert
    ADD CONSTRAINT uq_alert_application_type UNIQUE (application_id, alert_type),
    ADD CONSTRAINT fk_alert_application
        FOREIGN KEY (application_id) REFERENCES loan_application (application_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD INDEX idx_alert_type_created (alert_type, created_at);

ALTER TABLE utility_run
    ADD INDEX idx_utility_run_started (started_at);

ALTER TABLE ng_core_banking
    ADD CONSTRAINT uq_core_application UNIQUE (application_id),
    ADD CONSTRAINT fk_core_customer
        FOREIGN KEY (customer_id) REFERENCES customer (customer_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD CONSTRAINT fk_core_application
        FOREIGN KEY (application_id) REFERENCES loan_application (application_id)
        ON UPDATE RESTRICT ON DELETE RESTRICT,
    ADD CONSTRAINT chk_core_amounts
        CHECK (approved_amount > 0 AND disbursed_amount = approved_amount),
    ADD INDEX idx_core_customer (customer_id);

DELIMITER $$

CREATE TRIGGER trg_application_initial_status
BEFORE INSERT ON loan_application
FOR EACH ROW
BEGIN
    IF NEW.status <> 'DRAFT' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'New loan applications must start in DRAFT';
    END IF;
END$$

CREATE TRIGGER trg_application_status_transition
BEFORE UPDATE ON loan_application
FOR EACH ROW
BEGIN
    IF OLD.status <> 'DRAFT'
       AND (
           NOT (NEW.application_number <=> OLD.application_number)
           OR NOT (NEW.customer_id <=> OLD.customer_id)
           OR NOT (NEW.product <=> OLD.product)
           OR NOT (NEW.branch_code <=> OLD.branch_code)
           OR NOT (NEW.branch_name <=> OLD.branch_name)
           OR NOT (NEW.requested_amount <=> OLD.requested_amount)
           OR NOT (NEW.tenure_months <=> OLD.tenure_months)
           OR NOT (NEW.monthly_income <=> OLD.monthly_income)
           OR NOT (NEW.existing_monthly_obligations <=> OLD.existing_monthly_obligations)
           OR NOT (NEW.annual_interest_rate <=> OLD.annual_interest_rate)
           OR NOT (NEW.proposed_emi <=> OLD.proposed_emi)
           OR NOT (NEW.foir_percentage <=> OLD.foir_percentage)
           OR NOT (NEW.eligible <=> OLD.eligible)
           OR NOT (
               CAST(NEW.eligibility_reasons AS CHAR)
               <=> CAST(OLD.eligibility_reasons AS CHAR)
           )
           OR NOT (NEW.created_at <=> OLD.created_at)
       ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Application details are editable only while in DRAFT';
    END IF;

    IF OLD.status <> NEW.status AND NOT (
        (OLD.status = 'DRAFT' AND NEW.status IN ('UNDER_REVIEW', 'REJECTED'))
        OR (OLD.status = 'UNDER_REVIEW' AND NEW.status IN ('APPROVED', 'REJECTED'))
        OR (OLD.status = 'APPROVED' AND NEW.status = 'DISBURSED')
        OR (OLD.status = 'DISBURSED' AND NEW.status = 'EXIT')
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Invalid loan application status transition';
    END IF;

    IF OLD.status = 'DRAFT'
       AND NEW.status = 'UNDER_REVIEW'
       AND (
           NEW.eligible IS NOT TRUE
           OR NEW.submitted_at IS NULL
           OR NEW.annual_interest_rate IS NULL
           OR NEW.proposed_emi IS NULL
           OR NEW.foir_percentage IS NULL
           OR NEW.eligibility_reasons IS NULL
       ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Submission to UNDER_REVIEW requires a complete passing assessment';
    END IF;

    IF OLD.status = 'DRAFT'
       AND NEW.status = 'REJECTED'
       AND (
           NEW.eligible IS NOT FALSE
           OR NEW.eligibility_reasons IS NULL
           OR JSON_LENGTH(NEW.eligibility_reasons) = 0
       ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Submission rejection requires failed eligibility rules';
    END IF;

    IF OLD.status = 'UNDER_REVIEW'
       AND NEW.status = 'APPROVED'
       AND NEW.eligible IS NOT TRUE THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Only an eligible application can be approved';
    END IF;

    IF OLD.status = 'UNDER_REVIEW'
       AND NEW.status = 'REJECTED'
       AND CHAR_LENGTH(TRIM(COALESCE(NEW.decision_reason, ''))) = 0 THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Reviewer rejection requires a reason';
    END IF;

    IF OLD.status = 'APPROVED'
       AND NEW.status = 'DISBURSED'
       AND NOT EXISTS (
           SELECT 1
           FROM disbursement d
           WHERE d.application_id = NEW.application_id
             AND d.amount = NEW.requested_amount
       ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Application cannot move to DISBURSED without a full disbursement';
    END IF;

    IF OLD.status <> NEW.status
       AND NEW.status = 'EXIT'
       AND NOT EXISTS (
           SELECT 1
           FROM ng_core_banking cb
           WHERE cb.application_id = NEW.application_id
       ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Application cannot move to EXIT before core-banking push';
    END IF;
END$$

CREATE TRIGGER trg_history_no_update
BEFORE UPDATE ON application_history
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'Application history is immutable';
END$$

CREATE TRIGGER trg_history_no_delete
BEFORE DELETE ON application_history
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'Application history is immutable';
END$$

CREATE TRIGGER trg_disbursement_requires_approval
BEFORE INSERT ON disbursement
FOR EACH ROW
BEGIN
    DECLARE v_status VARCHAR(24);
    DECLARE v_requested_amount DECIMAL(13,2);

    SELECT status, requested_amount
      INTO v_status, v_requested_amount
      FROM loan_application
     WHERE application_id = NEW.application_id;

    IF v_status <> 'APPROVED' THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Disbursement requires an APPROVED application';
    END IF;

    IF NEW.amount <> v_requested_amount THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Disbursement amount must equal the approved requested amount';
    END IF;
END$$

CREATE TRIGGER trg_core_push_requires_disbursement
BEFORE INSERT ON ng_core_banking
FOR EACH ROW
BEGIN
    IF NOT EXISTS (
        SELECT 1
          FROM loan_application la
          JOIN disbursement d ON d.application_id = la.application_id
          JOIN customer c ON c.customer_id = la.customer_id
         WHERE la.application_id = NEW.application_id
           AND la.customer_id = NEW.customer_id
           AND la.status = 'DISBURSED'
           AND NEW.customer_name <=> c.name
           AND NEW.date_of_birth <=> c.date_of_birth
           AND NEW.address <=> c.address
           AND NEW.kyc_details <=> c.kyc_details
           AND la.requested_amount = NEW.approved_amount
           AND d.amount = NEW.disbursed_amount
           AND d.disbursed_at = NEW.disbursed_date
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'Core-banking row must match a successfully disbursed application';
    END IF;
END$$

DELIMITER ;
