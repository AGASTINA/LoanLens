# Requirements traceability checklist

This checklist maps the assignment requirements stated in the project request
and `DATABASE_DESIGN.md`. The referenced PDFs were not found in the workspace,
so page-by-page confirmation against their original wording remains open.

| ID | Requirement | Implementation evidence | Status |
|---|---|---|---|
| REQ-01 | Customer registration and unique mobile | `CustomerService`, `CustomerRepository`, database unique/check constraints | Implemented |
| REQ-02 | Customer search and selection | Console options 2–3; `CustomerRepository.search` | Implemented |
| REQ-03 | Draft create/edit and active-app restriction | `LoanService`, `LoanRepository`, generated unique key; draft edit audit | Implemented |
| REQ-04 | Age 21–60 inclusive | `EligibilityService`; `EligibilityServiceTest` | Implemented |
| REQ-05 | Product amount/tenure/income/rate configuration | `application.properties`, `LosConfiguration`, eligibility tests | Implemented |
| REQ-06 | EMI and FOIR <= 50% | `EligibilityService`; boundary tests | Implemented |
| REQ-07 | Eligibility reasons and submission history | `LoanService.submit`; transaction test seam | Implemented |
| REQ-08 | Credit decision and mandatory rejection reason | `LoanService.review`; database transition trigger | Implemented |
| REQ-09 | Application Form on approval | `ApplicationFormService`; console decision path | Implemented |
| REQ-10 | One full disbursement and unique reference | `LoanService.disburse`; schema unique/check/trigger | Implemented |
| REQ-11 | Status/history lookup | `LoanRepository.findHistory`; console option 10 | Implemented |
| REQ-12 | Overdue >2 days, alerts, daily CSV, run tracking | `OverdueUtilityService`, `UtilityRepository`, CSV export | Implemented |
| REQ-13 | Continuous and restart-safe core push | `CoreDataPushService`, scheduled polling, transaction and unique key | Implemented |
| REQ-14 | Six application/report queries | `ReportRepository`, `ReportService`, console tables and CSV | Implemented |
| REQ-15 | Seven-table relational schema and integrity rules | SQL scripts; `DATABASE_DESIGN.md`; ER diagram | Historical DB verification recorded |
| REQ-16 | Build and test | Maven / JUnit; see `PROJECT_STATUS.md` | See status |
| REQ-17 | Installation, architecture and workflow documentation | README and documents under `docs/` | Implemented |
| WEB-01 | Retain console and offer LoanLens browser UI | `LosApplication --web`; loopback `LoanLensHttpServer` | Implemented; static HTTP test passed |
| WEB-02 | Live dashboard, customers, applications, passport and audit timeline | LoanLens API delegates to existing JDBC services/repositories | Implemented; database acceptance pending |
| WEB-03 | Java eligibility simulator, EMI/FOIR, reports and CSV downloads | `/api/eligibility`, `EligibilityService`, `ReportService` | Implemented; database acceptance pending |
| WEB-04 | Automation centre and isolated-only business-date simulation | Utility service endpoints; `BusinessClock` demo guard | Implemented; database acceptance pending |
| WEB-05 | Responsive design, no framework or mock data | Vanilla assets under `src/main/resources/loanlens/` | Implemented; JavaScript syntax checked |

## Assignment-source check

`DATABASE_DESIGN.md` references `Assignment_1_Lending.pdf` and
`Lending_Assignment_Campus_Session.pdf`, but neither file was present in the
workspace search. Compare the project against the originals before final
submission, especially any rubric differences and the documented
`DISBURSED`/`EXIT` interpretation.
