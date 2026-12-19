# LoanLens project status

## Product scope

LoanLens includes a Java console workflow and a loopback-only browser interface
for customer onboarding, loan assessment, credit review, disbursement, reports,
and core-banking handoff. Both interfaces use shared JDBC services and the
MySQL schema defined by the setup scripts.

The project includes configurable product rules, transactional state changes,
application history, daily overdue processing, restart-safe core handoff,
six reports with CSV export, and automated tests.

## Validation record

The latest recorded Maven test run completed with 23 passed, 0 failed, 0 errors,
and 0 skipped, including the isolated MySQL workflow integration test. A Maven
package build was also recorded as successful. These are recorded results, not
a new run performed for this documentation update.

## Evaluation references

See [README.md](README.md) for setup and launch instructions,
[docs/TEST_CASES.md](docs/TEST_CASES.md) for test coverage,
[docs/REQUIREMENTS_TRACEABILITY.md](docs/REQUIREMENTS_TRACEABILITY.md) for
requirement mapping, and [DATABASE_DESIGN.md](DATABASE_DESIGN.md) for schema
and lifecycle details.
