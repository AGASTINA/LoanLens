USE newgen_mini_los;

-- Report 1: Application register.
-- Bind in order: product filter (NULL for all), product value,
-- status filter (NULL for all), status value.
SELECT
    la.application_number,
    c.name AS customer_name,
    la.product,
    la.requested_amount,
    la.proposed_emi,
    la.status,
    la.submitted_at
FROM loan_application la
JOIN customer c ON c.customer_id = la.customer_id
WHERE (? IS NULL OR la.product = ?)
  AND (? IS NULL OR la.status = ?)
ORDER BY la.created_at DESC, la.application_id DESC;

-- Report 2a: Application count and requested amount by product and status.
SELECT
    la.product,
    la.status,
    COUNT(*) AS application_count,
    SUM(la.requested_amount) AS total_requested_amount
FROM loan_application la
GROUP BY la.product, la.status
ORDER BY la.product, la.status;

-- Report 2b: Application count and requested amount by branch and product.
SELECT
    COALESCE(la.branch_code, 'UNASSIGNED') AS branch_code,
    COALESCE(la.branch_name, 'Unassigned') AS branch_name,
    la.product,
    COUNT(*) AS application_count,
    SUM(la.requested_amount) AS total_requested_amount
FROM loan_application la
GROUP BY COALESCE(la.branch_code, 'UNASSIGNED'),
         COALESCE(la.branch_name, 'Unassigned'),
         la.product
ORDER BY branch_code, la.product;

-- Report 3a: Daily disbursements by branch for an inclusive date range.
-- Bind start date then end date (DATE values; both calendar dates are included).
SELECT
    DATE(d.disbursed_at) AS disbursement_date,
    COALESCE(la.branch_code, 'UNASSIGNED') AS branch_code,
    COALESCE(la.branch_name, 'Unassigned') AS branch_name,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
JOIN loan_application la ON la.application_id = d.application_id
WHERE d.disbursed_at >= ?
  AND d.disbursed_at < DATE_ADD(?, INTERVAL 1 DAY)
GROUP BY DATE(d.disbursed_at),
         COALESCE(la.branch_code, 'UNASSIGNED'),
         COALESCE(la.branch_name, 'Unassigned')
ORDER BY disbursement_date, branch_code;

-- Report 3b: Monthly disbursements by branch for an inclusive date range.
SELECT
    YEAR(d.disbursed_at) AS disbursement_year,
    MONTH(d.disbursed_at) AS disbursement_month,
    COALESCE(la.branch_code, 'UNASSIGNED') AS branch_code,
    COALESCE(la.branch_name, 'Unassigned') AS branch_name,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
JOIN loan_application la ON la.application_id = d.application_id
WHERE d.disbursed_at >= ?
  AND d.disbursed_at < DATE_ADD(?, INTERVAL 1 DAY)
GROUP BY YEAR(d.disbursed_at), MONTH(d.disbursed_at),
         COALESCE(la.branch_code, 'UNASSIGNED'),
         COALESCE(la.branch_name, 'Unassigned')
ORDER BY disbursement_year, disbursement_month, branch_code;

-- Report 3c: Quarterly disbursements by branch for an inclusive date range.
SELECT
    YEAR(d.disbursed_at) AS disbursement_year,
    QUARTER(d.disbursed_at) AS disbursement_quarter,
    COALESCE(la.branch_code, 'UNASSIGNED') AS branch_code,
    COALESCE(la.branch_name, 'Unassigned') AS branch_name,
    COUNT(*) AS disbursement_count,
    SUM(d.amount) AS total_disbursed_amount
FROM disbursement d
JOIN loan_application la ON la.application_id = d.application_id
WHERE d.disbursed_at >= ?
  AND d.disbursed_at < DATE_ADD(?, INTERVAL 1 DAY)
GROUP BY YEAR(d.disbursed_at), QUARTER(d.disbursed_at),
         COALESCE(la.branch_code, 'UNASSIGNED'),
         COALESCE(la.branch_name, 'Unassigned')
ORDER BY disbursement_year, disbursement_quarter, branch_code;

-- Report 4: Overdue reviews as of the supplied business date.
-- Bind the same business date for both placeholders.
-- DATEDIFF > 2 means more than two calendar days.
SELECT
    la.application_number,
    c.name AS customer_name,
    la.requested_amount,
    DATEDIFF(?, DATE(la.submitted_at)) AS days_waiting
FROM loan_application la
JOIN customer c ON c.customer_id = la.customer_id
WHERE la.status = 'UNDER_REVIEW'
  AND la.submitted_at IS NOT NULL
  AND DATEDIFF(?, DATE(la.submitted_at)) > 2
ORDER BY la.submitted_at, la.application_id;

-- Report 5: Customers with one or more applications and no disbursement
-- across any of their applications. Each customer appears once.
SELECT
    c.customer_id,
    c.name AS customer_name,
    c.mobile
FROM customer c
WHERE EXISTS (
    SELECT 1
    FROM loan_application la
    WHERE la.customer_id = c.customer_id
)
AND NOT EXISTS (
    SELECT 1
    FROM loan_application la
    JOIN disbursement d ON d.application_id = la.application_id
    WHERE la.customer_id = c.customer_id
)
ORDER BY c.customer_id;

-- Report 6: Repeat applicants.
SELECT
    c.customer_id,
    c.name AS customer_name,
    COUNT(la.application_id) AS application_count,
    SUM(la.requested_amount) AS total_requested_amount
FROM customer c
JOIN loan_application la ON la.customer_id = c.customer_id
GROUP BY c.customer_id, c.name
HAVING COUNT(la.application_id) > 1
ORDER BY application_count DESC, c.customer_id;
