# Utility operations

## Overdue applications

The daily utility can be run from menu option 12 or automatically at
`utility.daily.time` (default `09:00`). It reads all `UNDER_REVIEW` applications
as of the business date, calculates days waiting using calendar days, and
marks only values greater than two as overdue.

It writes `pending_applications_yyyyMMdd.csv` under the configured output
directory. The CSV includes `OverdueFlag` (`Y` or `N`). The `OVERDUE_REVIEW`
system alert is inserted only for overdue applications and is idempotent on
reruns. Each attempt is recorded in `utility_run`; failures are marked FAILED
with their error message. A CSV write failure is surfaced and the run is
recorded as failed.

## CoreDataPush

CoreDataPush runs continuously at `utility.core.poll.seconds` (default 30) and
can also be run manually from menu option 13. It selects only `DISBURSED`
applications without a core row, rechecks status while holding a row lock,
inserts the snapshot and audit record in a transaction, and transitions to
`EXIT` after the insert. A failed operation rolls back and remains eligible
for the next poll; successful rows are no longer selected. On application
shutdown, the scheduler is stopped gracefully.

## Output files

- Daily pending CSV: `<output directory>\pending_applications_yyyyMMdd.csv`
- Report CSVs: `<output directory>\reports\`
- Application Forms: `<output directory>\application-forms\`
