# Sample report layouts

The following values are illustrative; the report screens show current
database rows and provide an optional CSV export.

## Application register

| application_number | customer_name | product | requested_amount | proposed_emi | status |
|---|---|---|---:|---:|---|
| LOS-EXAMPLE-001 | Example Applicant | PERSONAL | INR 250,000.00 | INR 8,326.39 | UNDER_REVIEW |

## Pipeline by product and status

| product | status | application_count | total_requested_amount |
|---|---|---:|---:|
| PERSONAL | UNDER_REVIEW | 2 | INR 400,000.00 |
| EDUCATION | APPROVED | 1 | INR 300,000.00 |

## Daily disbursements by branch

| disbursement_date | branch_code | branch_name | disbursement_count | total_disbursed_amount |
|---|---|---|---:|---:|
| 2026-12-18 | BR-01 | Central | 1 | INR 150,000.00 |

## Overdue reviews

| application_number | customer_name | requested_amount | days_waiting |
|---|---|---:|---:|
| LOS-EXAMPLE-002 | Example Customer | INR 100,000.00 | 3 |

The other report layouts include customers with no disbursement and repeat
applicants with application count and total requested amount. `ReportPresenter`
renders headers and rows as aligned console tables; monetary columns use Indian
grouping.
