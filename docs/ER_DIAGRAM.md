# Entity relationship diagram

```mermaid
erDiagram
    CUSTOMER ||--o{ LOAN_APPLICATION : owns
    LOAN_APPLICATION ||--o| DISBURSEMENT : disbursed_as
    LOAN_APPLICATION ||--o{ APPLICATION_HISTORY : audited_by
    LOAN_APPLICATION ||--o{ SYSTEM_ALERT : raises
    CUSTOMER ||--o{ NG_CORE_BANKING : copied_to
    LOAN_APPLICATION ||--o| NG_CORE_BANKING : pushed_as
    UTILITY_RUN {
        bigint run_id PK
        datetime started_at
        datetime completed_at
        varchar result
        int applications_processed
        int alerts_created
        text error_message
    }
    CUSTOMER {
        bigint customer_id PK
        varchar name
        date date_of_birth
        varchar mobile UK
        text address
        text kyc_details
    }
    LOAN_APPLICATION {
        bigint application_id PK
        varchar application_number UK
        bigint customer_id FK
        varchar product
        decimal requested_amount
        smallint tenure_months
        varchar status
    }
    DISBURSEMENT {
        bigint disbursement_id PK
        bigint application_id FK, UK
        varchar reference UK
        decimal amount
        datetime disbursed_at
    }
    APPLICATION_HISTORY {
        bigint history_id PK
        bigint application_id FK
        varchar action
        varchar new_status
        datetime performed_at
    }
    SYSTEM_ALERT {
        bigint alert_id PK
        bigint application_id FK
        varchar alert_type
        datetime created_at
    }
    NG_CORE_BANKING {
        bigint core_banking_id PK
        bigint customer_id FK
        bigint application_id FK, UK
        decimal approved_amount
        decimal disbursed_amount
        datetime disbursed_date
    }
```

`loan_application` has a generated nullable key for its active statuses. A
unique `(active_customer_id, product)` constraint allows subsequent
applications only after the previous application is rejected or disbursed.

