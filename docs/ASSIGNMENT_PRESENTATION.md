# LoanLens — Lending workspace

## Slide 1 — Objective

A JDBC-based mini loan origination system supporting customer onboarding,
eligibility assessment, credit decisions, disbursement and core-banking push.

## Slide 2 — Technology and architecture

Java 17+, Maven, MySQL 8, JDBC, model/service/repository/console layers.
Background utilities use a scheduled executor; output documents are CSV/text.

## Slide 3 — Data model

Seven InnoDB tables preserve customer, loan, disbursement, audit, alerts,
utility runs and the core-banking snapshot. Keys, checks, indexes, triggers and
RESTRICT foreign keys protect data integrity.

## Slide 4 — Loan workflow

`DRAFT -> UNDER_REVIEW -> APPROVED -> DISBURSED -> EXIT`; eligibility or
reviewer rejection moves the application to `REJECTED`. Every status-changing
operation records history transactionally.

## Slide 5 — Eligibility and controls

Product limits are configurable. Age, amount, tenure, income, reducing-balance
EMI and the 50% FOIR threshold are checked at submission. Database triggers
enforce legal state changes and full disbursement.

## Slide 6 — Operations and reports

Six reports are available from the console. The overdue utility creates
persistent idempotent alerts and a daily CSV. CoreDataPush retries unpushed
disbursements and moves successful rows to EXIT.

## Slide 7 — Verification and limitations

Unit tests exercise eligibility, monetary calculations, input validation,
CSV output, utility day thresholds and transaction rollback. Optional read-only
MySQL integration checks require a dedicated `_test` schema. Historical
database verification is documented; fresh live verification requires
credentials. The source assignment PDFs were not present in the workspace.
