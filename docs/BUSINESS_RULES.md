# Business rules

## Customer

- Name, date of birth and a unique ten-digit mobile number are required.
- Address and KYC text are optional because no structure was specified in the
  available capture requirements.
- Age is evaluated at submission using completed years and the configured
  business date. Ages 21 and 60 are eligible boundaries.

## Products and affordability

| Product | Minimum amount | Maximum amount | Tenure | Minimum monthly income | Annual rate |
|---|---:|---:|---:|---:|---:|
| PERSONAL | INR 50,000 | INR 500,000 | 12–60 months | INR 20,000 | 12% |
| EDUCATION | INR 100,000 | INR 1,000,000 | 12–84 months | INR 15,000 | 10% |

These are configurable defaults in `application.properties`, not hard-coded
assessment outcomes.

- Requested amount, income and tenure must be positive.
- Existing monthly obligations cannot be negative.
- EMI uses the standard reducing-balance formula with `BigDecimal` and
  `HALF_UP` rounding to two decimal places.
- FOIR is `(existing obligations + proposed EMI) / monthly income * 100`.
  FOIR equal to 50% passes; values above 50% fail.
- A complete assessment and failure reasons are saved at submission.

## Lifecycle and history

Allowed transitions are `DRAFT -> UNDER_REVIEW` or `REJECTED`,
`UNDER_REVIEW -> APPROVED` or `REJECTED`, `APPROVED -> DISBURSED`, and
`DISBURSED -> EXIT` after a successful core-banking insert.

- A customer may have only one active application per product.
- Rejections require a reason; the database trigger also enforces this for
  reviewer rejection.
- Application updates and their history entries share one transaction.
- History rows are immutable.
- One full disbursement is permitted per application. Its reference is globally
  unique.
- Database constraints/triggers provide a second line of enforcement for
  legal transitions and disbursement integrity.

## Utilities

- An application is overdue when `DATEDIFF(business_date, submitted_date) > 2`.
  Two days is not overdue; three days is.
- One persistent `OVERDUE_REVIEW` alert is stored per application. A unique
  `(application_id, alert_type)` key and `INSERT IGNORE` make reruns idempotent.
- CoreDataPush selects `DISBURSED` records without a core row, rechecks and
  locks each application in a transaction, inserts the customer/loan snapshot,
  records history and only then transitions to `EXIT`.
- Database state is the recovery queue; unpushed rows remain eligible after a
  restart.
