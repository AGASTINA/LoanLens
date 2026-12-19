# Newgen Mini Loan Origination System

A Java 17+, JDBC and MySQL console application for customer onboarding, loan
eligibility, application review, disbursement, reporting and utility processing.

## Requirements

- JDK 17 or newer.
- Maven 3.9 or newer.
- MySQL 8.0.16 or newer with the existing `newgen_mini_los` schema.

The application does not create, drop, seed or migrate the configured database
when it starts.

## Database setup

For a **new, empty installation only**, run `01_create_database.sql`,
`02_create_tables.sql`, and `03_constraints_indexes.sql` in that order. The
bootstrap scripts are not migrations and must not be rerun against an existing
schema. `03_constraints_indexes.sql` uses RESTRICT foreign-key actions; do not
use an older copy containing `ON UPDATE CASCADE` on the generated-key source.
Seed data is optional and should only be loaded into a disposable development
database.

For an existing installation, do not rerun bootstrap, repair, seed, backup, or
foreign-key matrix scripts. The application uses the schema selected by
`LOS_DB_URL`.

The post-repair verification script is read-only. Run it from CMD in the
project directory and enter the MySQL password at the prompt:

```cmd
"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -h localhost -P 3306 -u root -p --database=newgen_mini_los --batch --raw --verbose < "database\repair_plan\06_post_repair_verification.sql" > "database\repair_plan\06_post_repair_verification_results.txt" 2>&1
```

The script does not check table row counts. Run this separate read-only query
to capture the current counts (and compare with the historical 15-row repair
snapshot; account for valid changes since that snapshot):

```cmd
"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -h localhost -P 3306 -u root -p --database=newgen_mini_los --batch --raw --execute="SELECT 'customer' AS table_name, COUNT(*) AS row_count FROM customer UNION ALL SELECT 'loan_application', COUNT(*) FROM loan_application UNION ALL SELECT 'disbursement', COUNT(*) FROM disbursement UNION ALL SELECT 'application_history', COUNT(*) FROM application_history UNION ALL SELECT 'system_alert', COUNT(*) FROM system_alert UNION ALL SELECT 'utility_run', COUNT(*) FROM utility_run UNION ALL SELECT 'ng_core_banking', COUNT(*) FROM ng_core_banking"
```

## Configuration

`src/main/resources/application.properties` contains non-secret defaults:
database URL, utility schedule, output directory and product rules. Override
values with environment variables:

- `LOS_DB_URL` (default: `jdbc:mysql://localhost:3306/newgen_mini_los?serverTimezone=UTC`)
- `LOS_DB_USER`
- `LOS_DB_PASSWORD` (required; never store it in source control)
- `LOS_BUSINESS_DATE` (optional fixed date in `yyyy-MM-dd`; blank uses today's date)
- `LOS_OUTPUT_DIRECTORY` (default: `reports`)
- `LOS_UTILITY_DAILY_TIME` (default: `09:00`)
- `LOS_CORE_POLL_SECONDS` (default: `30`)

Product-specific settings are in `application.properties`, for example
`rules.personal.minimum.amount` and `rules.education.annual.rate`.

PowerShell can prompt for the password without echoing it, then start the app:

```powershell
$secure = Read-Host "MySQL password" -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try { $env:LOS_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr) }
$env:LOS_DB_USER = "root"
$env:LOS_DB_URL = "jdbc:mysql://localhost:3306/newgen_mini_los?serverTimezone=UTC"
mvn exec:java
```

## Build, tests and launch

```powershell
mvn test
mvn package
mvn exec:java
```

The console remains the default. Start LoanLens with
`mvn exec:java -Dexec.args="--web"`; it binds to loopback at
`http://localhost:8080` (override with `LOANLENS_PORT`) and shares the existing
services, repositories and background utilities. No CORS is enabled.

Enable the LoanLens business-date simulator only against an isolated
`newgen_mini_los_test_*` or `newgen_mini_los_demo_*` schema with
`LOANLENS_DEMO_MODE=true`. Startup rejects this mode for the live database.

The MySQL workflow integration test uses an ephemeral MySQL 8.0.46 Testcontainers
container by default, or the isolated local schema described below. It never
connects to or modifies the configured live application database. Unit tests
do not need Docker or database credentials.

### Local MySQL integration test (when Docker is unavailable)

Use a new, empty schema for each local integration run. The test validates that
the schema name starts with `newgen_mini_los_test_` and refuses to initialize a
schema containing tables. It creates the seven tables, constraints and
triggers from the bootstrap scripts, then leaves the test data in that schema
for review. It does not drop schemas or connect to `newgen_mini_los`.

From CMD in the project directory, create an isolated schema; `-p` prompts for
the MySQL password without putting it in the command:

```cmd
"C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" -h localhost -P 3306 -u root -p --execute="CREATE DATABASE newgen_mini_los_test_20261219_130000 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci"
```

In PowerShell, set the test connection and enter the password through a
non-echoing secure prompt, then run the integration test:

```powershell
$env:LOS_TEST_DB_URL = "jdbc:mysql://localhost:3306/newgen_mini_los_test_20261219_130000?serverTimezone=UTC"
$env:LOS_TEST_DB_USER = "root"
$secure = Read-Host "MySQL test password" -AsSecureString
$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
try {
    $env:LOS_TEST_DB_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    mvn test
}
finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
    Remove-Item Env:LOS_TEST_DB_PASSWORD -ErrorAction SilentlyContinue
}
```

This local mode runs the same `MySqlWorkflowIntegrationTest` as Testcontainers.
After it passes, launch the console against that test schema (not the live
database) from PowerShell:

```powershell
$env:LOS_DB_URL = "jdbc:mysql://localhost:3306/newgen_mini_los_test_20261219_130000?serverTimezone=UTC"
$env:LOS_DB_USER = "root"
$secure = Read-Host "MySQL test password" -AsSecureString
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

## Console workflow

The menu supports customer registration and search, draft creation/editing,
eligibility submission, review and credit decision, Application Form
generation, disbursement, status/history lookup, all six reports, manual
overdue processing, CoreDataPush processing and exit.

Approval generates an Application Form under
`reports/application-forms/`. Report CSV exports are written under
`reports/reports/`. The daily overdue utility writes
`reports/pending_applications_yyyyMMdd.csv` with an `OverdueFlag` column.

The application schedules the overdue utility daily at
`utility.daily.time`, processes the CoreDataPush queue at the configured poll
interval and shuts down its background scheduler when the console exits.

## LoanLens web workflow

LoanLens is a Java 17 `HttpServer` with HTML, CSS and vanilla JavaScript. It
provides a live action dashboard, customer and application search, draft
creation/editing, Java-calculated eligibility what-if, a loan passport and
audit timeline, all report views and CSV downloads, manual automation controls,
and isolated-demo date simulation.

## Project documentation

See [docs/BUSINESS_RULES.md](docs/BUSINESS_RULES.md),
[docs/ER_DIAGRAM.md](docs/ER_DIAGRAM.md),
[docs/SYSTEM_ARCHITECTURE.md](docs/SYSTEM_ARCHITECTURE.md),
[docs/UTILITIES.md](docs/UTILITIES.md),
[docs/TEST_CASES.md](docs/TEST_CASES.md),
[docs/SAMPLE_REPORTS.md](docs/SAMPLE_REPORTS.md),
[docs/SAMPLE_APPLICATION_FORM.txt](docs/SAMPLE_APPLICATION_FORM.txt),
[docs/ASSIGNMENT_PRESENTATION.md](docs/ASSIGNMENT_PRESENTATION.md),
[docs/LoanLens_LOS_Presentation.pptx](docs/LoanLens_LOS_Presentation.pptx),
[docs/CLEANUP_PLAN.md](docs/CLEANUP_PLAN.md), and
[docs/REQUIREMENTS_TRACEABILITY.md](docs/REQUIREMENTS_TRACEABILITY.md).

The two assignment PDFs referenced by `DATABASE_DESIGN.md` were not present in
the inspected workspace. The traceability checklist therefore maps the
requirements provided in the project documentation and task request; verify
page-specific rubric wording against the original PDFs before submission.
