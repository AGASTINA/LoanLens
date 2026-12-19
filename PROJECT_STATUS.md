# Project status

Updated: 2026-12-19 14:14 IST

## Completed

- Added `com.newgen.los.LosApplication` and wired the existing JDBC-backed
  services into a 14-option console workflow.
- Added review queue, status/history display, credit decisions, operator
  validation, draft-edit audit rows and Application Form generation on approval.
- Added daily overdue processing, persistent deduplicated alerts, pending CSV
  output and `utility_run` success/failure tracking.
- Added scheduled CoreDataPush polling, retryable database-backed queue
  discovery, transactional core snapshot/history/EXIT updates and manual
  processing.
- Added report service, branch filtering, aligned console tables and CSV
  exports for the six assignment reports.
- Corrected Indian digit grouping in `MoneyFormatter`; the test caught and
  prevented a formatting regression.
- Updated the fresh-schema bootstrap foreign keys to RESTRICT without running
  any SQL against the existing database.
- Added README, business rules, ER and architecture diagrams, utility notes,
  sample reports, sample Application Form, presentation outline, traceability
  checklist, test cases and updated database repair status.
- Added unit tests and an isolated MySQL Testcontainers lifecycle suite.
- Added LoanLens: loopback-only Java HTTP API, responsive vanilla web assets,
  live dashboard, customer/application actions, Java eligibility simulator,
  passport/history, all report views/CSV, automation controls and
  isolated-database business-date simulation.
- Added focused tests for JSON encoding, static HTTP serving and simulator
  gating; extended the isolated MySQL workflow suite with HTTP customer-to-EXIT
  and report-export coverage.
- Added an eight-slide PowerPoint, LoanLens architecture/traceability/test
  documentation and a no-delete cleanup plan.
- Refined LoanLens with data-driven journey counts, product progress bars,
  actionable overdue cards, readable status labels, responsive headers and an
  isolated-demo indicator; retained existing theme and application flows.
- Fixed blank customer search by adding an unfiltered customer-list API path;
  customer and application controls now render before requests and keep local
  errors visible. Added customer details/application actions, application
  filters, report filter validation, review-run history and date reset.
- Rebranded the website and generated Application Form as LoanLens.
- Added case-insensitive partial customer-name/mobile search, an unfiltered
  customer list path, inline registration validation/feedback and a clear
  search action. Registered `/api/automation/history` explicitly; it returns
  persisted `utility_run` records and an empty collection when none exist.
- Removed demo/test labels from customer-facing LoanLens pages while keeping
  the isolated-date safeguards unchanged.
- Updated the presentation text to remove legacy branding and outdated
  setup/assignment notes.
- Copied repair evidence to a user-restricted local archive outside the project;
  verified SHA-256 equality and retained every original.

## Build and tests

- JDK: 17.0.21; Maven: 3.9.11.
- `mvn test` with isolated local MySQL: **BUILD SUCCESS**, 23 passed,
  0 failed, 0 errors, 0 skipped (7.118 s).
- `MySqlWorkflowIntegrationTest`: **passed** (3.354 s) on
  `newgen_mini_los_test_20261219_140000`. Its empty-schema guard passed before
  initialization; `SHOW TABLES` confirmed all seven required tables.
- `mvn package`: **BUILD SUCCESS**; produced
  `target/mini-los-1.0.0.jar`.
- User-confirmed LoanLens startup at `http://localhost:8080` with
  database-backed records displayed.
- Latest frontend checks: `node --check` passed; Node rendering/API tests
  **3/3 passed**;
  `mvn -Dtest=LoanLensHttpServerTest,CustomerServiceValidationTest test`
  passed; `mvn -DskipTests package` passed. No integration test was run.
- Earlier runtime probes against the stale instance returned 400 for
  `GET /api/customers` and 404 for `/api/automation/history`. After the
  current package, the workspace shell and browser both report connection
  refused; the new endpoints are not runtime-verified. No database writes
  were performed.
- The test schema is now populated; do not rerun integration tests against it.
- Node `--check` passed for `src/main/resources/loanlens/app.js`.
- Test coverage includes age and product eligibility boundaries, EMI, FOIR,
  mobile validation, rejection reasons, JSON escaping, overdue day thresholds,
  CSV generation/escaping, Indian currency formatting, and transaction
  commit/rollback. The MySQL integration case covers persistence constraints,
  full service/API workflow, alerts, core-push restart/idempotency and reports.

## Database repair and verification

- **Complete.** The user confirmed the live post-repair verification ran and
  was independently reviewed; evidence is recorded in
  `database/repair_plan/06_post_repair_verification_results.txt`.
- Seven InnoDB tables and primary keys; six RESTRICT/RESTRICT foreign keys;
  seven unique constraints; twelve CHECK constraints; six triggers; supporting
  indexes; STORED `active_customer_id` and composite active-application
  constraint verified.
- Duplicate checks: 0 duplicate groups; orphan checks: 0 rows; CHECK
  violations: 0. Counts: customer 3, loan_application 4, disbursement 1,
  application_history 6, system_alert 0, utility_run 0, ng_core_banking 1
  (15 total; unchanged from the repair snapshot).
- No repair, backup, restoration, FK matrix, or repeated diagnostics were run.

## Pending / blockers

- Restart the running app with the secure isolated-schema environment, then
  recheck customer registration/search and automation history. No listener was
  reachable during this turn, so database persistence and live endpoint results
  remain unverified. Do not initialize or rerun integration tests against the
  populated test schema.
- Console manual launch remains unverified.
- No assignment PDFs or `references` folder were found in the workspace.
  Compare the checklist and presentation against both originals when supplied.

## Modified and added project files

- Root: `03_constraints_indexes.sql`, `DATABASE_DESIGN.md`, `README.md`,
  `PROJECT_STATUS.md`, `pom.xml`.
- Java application: `LosApplication.java`, `console/ConsoleApplication.java`,
  `config/BusinessClock.java`, `config/Database.java`,
  `config/LosConfiguration.java`, `dao/CustomerRepository.java`,
  `dao/LoanRepository.java`,
  `dao/ReportRepository.java`, new `dao/UtilityRepository.java`,
  `service/CustomerService.java`, `service/EligibilityService.java`,
  `service/LoanService.java`, `service/ApplicationFormService.java`,
  `service/CoreDataPushService.java`, `service/OverdueUtilityService.java`,
  `service/ReportService.java`,
  new application-history, core-push,
  overdue-run and pending-application model records, `util/CsvExporter.java`,
  `util/MoneyFormatter.java`, `util/ReportPresenter.java`,
  `web/LoanLensHttpServer.java` and `web/JsonCodec.java`.
- Web assets updated: `src/main/resources/loanlens/index.html`, `app.css`,
  `app.js`.
- Frontend regression test: `src/test/frontend/loanlens-rendering.test.cjs`.
- Tests: transaction, workflow, customer validation, eligibility, review,
  overdue, JSON, CSV, currency, business clock and HTTP static asset tests
  under `src/test/java`; `src/test/frontend/loanlens-rendering.test.cjs`.
- Documentation: `docs/` business rules, ER diagram, system architecture,
  utilities, test cases, sample reports, sample Application Form, assignment
  presentation outline and traceability; `ASSIGNMENT_PRESENTATION.md`,
  `SAMPLE_APPLICATION_FORM.txt`, `LoanLens_LOS_Presentation.pptx` and
  `CLEANUP_PLAN.md`.

No secrets or database credentials were added to project files.
