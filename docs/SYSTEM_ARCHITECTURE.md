# System architecture and workflow

```mermaid
flowchart LR
    Operator[Console operator] --> Console[ConsoleApplication]
    Officer[LoanLens officer] --> UI[LoanLens HTML / CSS / JavaScript]
    UI --> HTTP[Loopback Java HttpServer / form API]
    HTTP --> CustomerService
    HTTP --> LoanService
    HTTP --> Reports
    HTTP --> Form
    HTTP --> Overdue
    HTTP --> Core
    Console --> CustomerService[CustomerService]
    Console --> LoanService[LoanService]
    Console --> Reports[ReportService]
    Console --> Form[ApplicationFormService]
    Console --> Overdue[OverdueUtilityService]
    Console --> Core[CoreDataPushService]
    CustomerService --> CustomerRepo[CustomerRepository]
    LoanService --> Eligibility[EligibilityService]
    LoanService --> LoanRepo[LoanRepository]
    Reports --> ReportRepo[ReportRepository]
    Overdue --> UtilityRepo[UtilityRepository]
    CustomerRepo --> Database[Database / JDBC transactions]
    LoanRepo --> Database
    ReportRepo --> Database
    UtilityRepo --> Database
    Database --> MySQL[(MySQL 8)]
    Form --> Files[(Application Form files)]
    Reports --> Files
    Overdue --> Files
    Scheduler[Daily / polling scheduler] --> Overdue
    Scheduler --> Core
```

LoanLens is served from the same Java process using JDK `HttpServer`, binds to
loopback, and calls the existing services/repositories. It adds no framework,
database schema, or cross-origin endpoint. `--web` selects the web UI; the
default remains the console.

The what-if panel calls `EligibilityService`; the web client contains no
eligibility or EMI implementation. Business-date simulation is enabled only
when explicitly requested for a database named `newgen_mini_los_test_*` or
`newgen_mini_los_demo_*`.

## Lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> UNDER_REVIEW: eligible assessment
    DRAFT --> REJECTED: eligibility failure + reasons
    UNDER_REVIEW --> APPROVED: credit approval
    UNDER_REVIEW --> REJECTED: reviewer reason
    APPROVED --> DISBURSED: full disbursement + history transaction
    DISBURSED --> EXIT: core row inserted + history transaction
```

Each state transition and its audit row use one JDBC transaction. The schema
triggers reject invalid transitions independently of the console.
