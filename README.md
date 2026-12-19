# Newgen Mini Loan Origination System
## LoanLens

LoanLens is a Java-based loan origination system for customer onboarding,
eligibility assessment, credit review, disbursement, reporting, and core-banking
handoff. Operators can use the interactive console or the browser-based LoanLens
workspace. Both interfaces use the same services and MySQL database.

## Features

- Customer registration, search, and application management.
- Configurable PERSONAL and EDUCATION loan rules with EMI and FOIR assessment.
- Credit decisions with rejection reasons, generated application forms, and
  application history.
- Full disbursement recording and restart-safe core-banking handoff.
- Six reports with filtering, branch grouping, and CSV export.
- Scheduled overdue review checks and persistent, duplicate-safe alerts.
- Loopback-only web interface and HTTP API.

## Technology

- Java 17+
- Maven 3.9+
- MySQL 8.0.16+
- JDBC, JUnit 5, and Testcontainers
- JDK `HttpServer`, HTML, CSS, and vanilla JavaScript

## Architecture

The console and web API share the customer, loan, eligibility, report, form,
and utility services. Repository classes access MySQL through JDBC; application
state changes and their audit records are committed transactionally. Database
constraints and triggers enforce key lifecycle and integrity rules.

See [System Architecture](docs/SYSTEM_ARCHITECTURE.md) and
[Database Design](DATABASE_DESIGN.md).

## Database setup

Create a **new, empty** MySQL database using the bootstrap scripts in order:

```cmd
mysql -u root -p < 01_create_database.sql
mysql -u root -p newgen_mini_los < 02_create_tables.sql
mysql -u root -p newgen_mini_los < 03_constraints_indexes.sql
```

These examples assume the MySQL command-line client is on `PATH`.

These are one-time setup scripts, not migrations. Do not run them against an
existing database. The application does not create, drop, seed, or migrate its
configured database at startup. `04_seed_data.sql` is optional illustrative
data for a disposable development database only. `05_reports.sql` contains
read-only report queries.

## Secure configuration

The default database name is `newgen_mini_los`. Configure the connection with
environment variables:

- `LOS_DB_URL` — JDBC URL (default:
  `jdbc:mysql://localhost:3306/newgen_mini_los?serverTimezone=UTC`)
- `LOS_DB_USER` — MySQL user
- `LOS_DB_PASSWORD` — required password; keep it out of source control
- `LOS_OUTPUT_DIRECTORY` — generated output directory (default: `reports`)
- `LOS_BUSINESS_DATE` — optional business date in `yyyy-MM-dd`
- `LOS_UTILITY_DAILY_TIME` — daily overdue run time (default: `09:00`)
- `LOS_CORE_POLL_SECONDS` — core handoff polling interval (default: `30`)

Product rule defaults are in `src/main/resources/application.properties`.
Override connection secrets through the environment; do not put passwords in
that file.

In PowerShell, enter the password without echoing it and remove it from the
environment after launch:

```powershell
$env:LOS_DB_URL = "jdbc:mysql://localhost:3306/newgen_mini_los?serverTimezone=UTC"
$env:LOS_DB_USER = "root"
$secure = Read-Host "MySQL password" -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $env:LOS_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    mvn exec:java
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    Remove-Item Env:LOS_DB_PASSWORD -ErrorAction SilentlyContinue
}
```

Use a dedicated isolated test database for integration testing; never point
tests at a live or populated application database. Business-date simulation
(`LOANLENS_DEMO_MODE=true`) is restricted to dedicated test/demo database names.

## Build, test, and launch

Run from the project directory:

```powershell
mvn test
mvn package
```

The MySQL workflow integration test uses an ephemeral MySQL Testcontainers
instance when Docker is available. If Docker is unavailable, that integration
test is skipped unless the dedicated isolated test connection variables
`LOS_TEST_DB_URL`, `LOS_TEST_DB_USER`, and `LOS_TEST_DB_PASSWORD` are supplied.
Use a newly created, empty test schema for each local integration run; the test
checks the schema name and refuses to initialize a schema that already has
tables. Unit tests require neither MySQL credentials nor Docker.

Start the console:

```powershell
mvn exec:java
```

Start the web workspace instead:

```powershell
mvn exec:java -Dexec.args="--web"
```

The web server binds to loopback at `http://localhost:8080`. Set
`LOANLENS_PORT` to choose another port. Background overdue and core-banking
utilities run with the application.

## Documentation

- [Business Rules](docs/BUSINESS_RULES.md)
- [Database Design](DATABASE_DESIGN.md)
- [Entity Relationship Diagram](docs/ER_DIAGRAM.md)
- [System Architecture and Workflow](docs/SYSTEM_ARCHITECTURE.md)
- [Utility Operations](docs/UTILITIES.md)
- [Test Cases](docs/TEST_CASES.md)
- [Requirements Traceability](docs/REQUIREMENTS_TRACEABILITY.md)
- [Sample Reports](docs/SAMPLE_REPORTS.md)
- [Sample Application Form](docs/SAMPLE_APPLICATION_FORM.txt)
- [Presentation](docs/LoanLens_LOS_Presentation.pptx)
