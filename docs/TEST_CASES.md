# Test cases and execution results

## Recorded execution

The previously recorded `mvn test` run completed with 23 passed, 0 failed,
0 errors, and 0 skipped. The isolated MySQL workflow integration test and
`mvn package` were also recorded as successful. These are historical results,
not a new run performed during documentation cleanup. To run the current suite,
use `mvn test` as described in the README.

| Result | Count |
|---|---:|
| Passed | 23 |
| Failed | 0 |
| Errors | 0 |
| Skipped | 0 |
| Total | 23 |

## Unit test cases

| Case | Expected | Actual |
|---|---|---|
| Age 21 and 60 boundaries | Eligible if remaining rules pass | Passed |
| Age below 21, above 60, and future DOB | Ineligible with reason | Passed |
| PERSONAL amount, tenure, income limits | Reject below/above configured range | Passed |
| EDUCATION amount, tenure, income limits | Reject outside configured range | Passed |
| FOIR exactly 50% and above 50% | Accept 50%; reject greater value | Passed |
| EMI decimal calculation | Known amount rounded to two decimals | Passed |
| Mobile format | Accept trimmed ten digits; reject null/invalid length/non-digit | Passed |
| Credit decision validation | Require reviewer and rejection reason | Passed |
| JSON reason escaping | Preserve quote, slash and newline escapes | Passed |
| Overdue boundary | Two calendar days false; three days true | Passed |
| Transaction handling | Commit success; rollback and close after failure | Passed |
| Report CSV escaping | Quote commas and embedded quotes | Passed |
| Pending CSV | Include days waiting and OverdueFlag Y/N | Passed |
| Indian currency formatting | Group digits and round to two decimals | Passed |
| LoanLens JSON responses | Encode records, lists, and quoted text correctly | Passed |
| LoanLens static HTTP serving | Serve UI and script over loopback HTTP | Passed |
| Demo business date | Allow only when explicitly enabled | Passed |

## MySQL workflow integration coverage

`MySqlWorkflowIntegrationTest` exercises backend services and the LoanLens HTTP
workflow against an isolated MySQL database:

- Unique mobile and one-active-application constraints.
- Invalid status transition rejection and rollback.
- Draft editing, eligibility submission, mandatory rejection reason and
  approval.
- Application Form creation.
- Single disbursement and globally unique references.
- CoreDataPush queue recovery from a fresh service instance, EXIT transition
  and idempotent subsequent processing.
- Two-day versus three-day overdue behavior, persistent alert deduplication,
  utility-run success records and pending CSV output.
- Application register, product/status and branch/product pipeline, daily,
  monthly and quarterly disbursements, overdue, no-disbursement and repeat
  applicant reports.
- LoanLens API customer creation, draft submission, approval, Application Form,
  disbursement, CoreDataPush to EXIT, dashboard/passport reads and report CSV.

Use a new, empty test database for each local integration run. The test refuses
to initialize a schema that already contains tables and does not connect to the
configured application database.
