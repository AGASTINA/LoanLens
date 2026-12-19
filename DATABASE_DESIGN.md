# Newgen Mini Loan Origination System — Database Design

## Tables and purpose

The assignment specifies six logical tables and a separate `NG_CORE_BANKING` destination:

1. **customer** — customer identity and contact fields. The assignment requires name, DOB, and unique mobile. `address` and `kyc_details` are nullable because they appear in the core-banking payload but are not defined in the capture requirements.
2. **loan_application** — customer/product/branch, requested lending terms, assessment snapshot, status and decision data. EMI and FOIR inputs/results are kept here as suggested by Assignment 1. `eligibility_reasons` uses MySQL JSON to preserve multiple failed rules.
3. **disbursement** — one disbursement row per application with a globally unique reference and amount/date.
4. **application_history** — append-only action/status audit entries with actor, timestamp and remarks.
5. **system_alert** — persistent alerts. The unique application/type key prevents duplicate overdue alerts on utility reruns.
6. **utility_run** — execution timing, result, processed counts and error details.
7. **ng_core_banking** — destination snapshot containing the required customer/application identifiers, name, address, DOB, KYC details and approved/disbursed amounts and date.

Product rules are intentionally not a required table: Assignment 1 allows them to remain configurable application settings. The application stores the interest rate and assessment results used at submission so later rule changes do not rewrite historical assessments.

The scripts target MySQL 8.0.16 or later. SQL table identifiers use lowercase consistently, including `ng_core_banking`; keep that spelling in JDBC because MySQL table-name case sensitivity varies by operating system.

## Java implementation

The application uses the assignment's Java 17, JDBC, and MySQL stack with
model/service/DAO, console, and utility layers. It uses prepared statements,
`BigDecimal` for monetary calculations, and explicit transactions for draft
creation/editing, submission, review decisions, disbursement, overdue alert
creation, and core-banking push. The console entry point is
`com.newgen.los.LosApplication`.

The console provides the full customer-to-core-banking workflow, six reports
with table and CSV presentation, Application Form generation, a daily overdue
utility, and continuous restart-recoverable CoreDataPush processing. Runtime
configuration and secret handling are documented in `README.md`.

## Keys, constraints and indexes

- Every table has a surrogate primary key.
- Customer mobile, application number, disbursement application ID, disbursement reference, alert `(application_id, alert_type)`, and core-banking `application_id` are unique.
- `loan_application.active_customer_id` is a generated nullable key: populated for `DRAFT`, `UNDER_REVIEW`, and `APPROVED`, null otherwise. A unique `(active_customer_id, product)` index enforces one active application per customer/product while allowing later applications after rejection or disbursement.
- Foreign keys use `RESTRICT` on delete to preserve lending/audit history.
- Checks validate product/status values, positive requested amount/income/tenure, nonnegative obligations, and valid assessment/disbursement amounts.
- Mobile format is checked as exactly ten digits. Age and future-DOB validation are evaluated on submission against the configurable business date, not with a time-dependent database check.
- Indexes support customer lookup, application register/pipeline filters, branch reporting, overdue scans, history timelines and disbursement date reports.
- `idx_customer_name` supports the assignment's customer search by name. Nullable branch fields are rendered as `UNASSIGNED` in branch reports.
- DB triggers enforce DRAFT-only editing, legal status transitions, require a complete passing assessment for submission, require failed eligibility reasons for submission rejection, require a reviewer reason for reviewer rejection, require an approved application and full disbursement before status change, validate core-banking customer snapshot values against the customer row, prevent moving to `EXIT` before the core insert, and make application history immutable.

## Relationships and cardinalities

- `customer 1 — 0..many loan_application`; each application has exactly one customer.
- `loan_application 1 — 0..1 disbursement`.
- `loan_application 1 — 0..many application_history`.
- `loan_application 1 — 0..many system_alert`, limited to one alert for each alert type.
- `customer 1 — 0..many ng_core_banking`; each core row relates to one customer.
- `loan_application 1 — 0..1 ng_core_banking`.
- `utility_run` is an independent record; the assignment requests run-level counts, not a per-application run-detail table.

## Text ER diagram

```text
CUSTOMER ||--o{ LOAN_APPLICATION : owns
LOAN_APPLICATION ||--o| DISBURSEMENT : has
LOAN_APPLICATION ||--o{ APPLICATION_HISTORY : records
LOAN_APPLICATION ||--o{ SYSTEM_ALERT : raises (one per alert type)
CUSTOMER ||--o{ NG_CORE_BANKING : copied as
LOAN_APPLICATION ||--o| NG_CORE_BANKING : pushed as

UTILITY_RUN (standalone run record)
```

## Status, transactions and idempotency

The stored lifecycle is `DRAFT → UNDER_REVIEW → APPROVED → DISBURSED → EXIT`, with rejection paths from `DRAFT` and `UNDER_REVIEW` to `REJECTED`. Submission, decision, and disbursement updates must each run with the corresponding history insert in one database transaction; failure rolls back the complete operation.

For disbursement, the service should lock the application row, verify `APPROVED`, then insert the disbursement and update the status/history atomically. The unique application constraint prevents a second disbursement, the unique reference constraint prevents reference reuse, and the trigger rejects non-approved or partial disbursements.

For core push, select `DISBURSED` applications without a core row, then insert the destination row and update status to `EXIT` in one transaction. If a failure occurs, rollback leaves the case `DISBURSED` and eligible for retry. The unique core application key prevents duplicate rows. The overdue utility can use an insert-if-absent pattern; the unique alert key makes reruns safe.

The JDBC implementation must disable auto-commit, lock/read the application, perform the inserts and status/history updates, commit only after all steps succeed, and roll back on any SQL exception. For core push, insert the validated core snapshot before setting status to `EXIT`, as required by the trigger.

## Six SQL reports

`05_reports.sql` contains parameterized JDBC-style queries (`?` placeholders):

1. Application register, filterable by product and status.
2. Product/status pipeline totals, plus branch/product totals.
3. Daily, monthly, and quarterly disbursement totals by branch for inclusive date ranges.
4. Current overdue reviews, using the supplied business date and `DATEDIFF > 2`.
5. Customers with applications but no disbursement across any application, once per customer.
6. Repeat applicants with application count and total requested amount (`GROUP BY` and `HAVING`).

## Source ambiguities and chosen interpretations

- **CREDIT APPROVAL:** the workflow diagrams describe this stage, while state-control rules transition from `UNDER_REVIEW` to `APPROVED`. The schema stores `APPROVED`; credit approval/document generation is treated as an action, not an additional status.
- **DISBURSED versus EXIT:** the state-control section calls `DISBURSED` terminal, but the CoreDataPush requirement moves successfully pushed cases to `EXIT`. To preserve both workflow requirements, the database permits only the system transition `DISBURSED → EXIT` after a core row exists; `REJECTED` and `EXIT` are terminal. This conflict should be confirmed with the assignment owner if strict interpretation is required.
- **Overdue alert cadence:** one passage says an alert “for the day,” but the suggested unique `(application_id, alert_type)` and no-duplicates requirement support one persistent overdue alert per application/type. This design follows that key.
- **Address/KYC:** the destination payload requires these values, but capture requirements do not define their formats or collection. They are nullable text fields pending clarification; no KYC/address structure is assumed.
- **Evaluation rubric:** the original assignment and campus-session presentation differ in mark allocations; this does not change the database model.

## Seed data

`04_seed_data.sql` contains clearly labeled illustrative rows, including the assignment's worked EMI/FOIR figures, an overdue-review example, a disbursed/core-banking example, and records to exercise repeat-applicant/no-disbursement reports. It refuses to run if its sample identifiers already exist and rolls back if any statement fails.

## Script execution and rerun policy

Run `01_create_database.sql`, `02_create_tables.sql`, `03_constraints_indexes.sql`, then `04_seed_data.sql`, each once against a fresh schema. `02` and `03` are bootstrap DDL, not migrations; they intentionally fail rather than silently accepting an existing or partially upgraded schema. If setup stops partway through, inspect the schema before continuing—do not rerun blindly or drop a database containing data. `04` guards against duplicate sample data and rolls back on errors. `05_reports.sql` is read-only and can be run repeatedly.

The read-only post-repair script is
`database/repair_plan/06_post_repair_verification.sql`. It validates metadata,
duplicates, orphans and rule violations, but does not check row counts. Use the
separate count query in `README.md` to compare current counts with the
historical before/after repair snapshot.

## Source references

- `Assignment_1_Lending.pdf`: rules and transactions p. 3; tables and reports p. 4; utility, verification and rubric p. 5.
- `Lending_Assignment_Campus_Session.pdf`: workflow pp. 4–6; calculations and product rules pp. 7–8; validation/state integrity pp. 9–10; tables and reports pp. 11–12; verification and rubric pp. 13–14.

The referenced PDFs were not present in the inspected workspace. Page-specific
traceability and rubric differences are documented as a pending source check
in `docs/REQUIREMENTS_TRACEABILITY.md`.
