# Submission cleanup plan

No project files have been removed.

## Archived evidence

Copies of the SQL backup, backup verification output, final post-repair
verification output and live diagnostics log are stored outside the submission
tree. Original evidence remains local and is not included in this repository.
Private archive details are intentionally omitted from the public submission.

## Review candidates — approval required before removal

| Candidate | Reason to exclude from a submission package | Safe action |
|---|---|---|
| `database/repair_plan/oracleJdk-27/` | Bundled JDK is unrelated to the LOS runtime and makes the project tree very large | Remove only after owner confirms it is not needed for repair provenance |
| `hs_err_pid*.log`, `replay_pid*.log` at project root | Local JVM crash artifacts, not application documentation | Retain until crash evidence is no longer needed |
| `target/` | Regenerable Maven output | Exclude from delivery; `mvn clean` only with approval |
| `database/backups/` and `database/repair_plan/*results.txt` | Sensitive historical backup and operational evidence | Keep originals until owner approves excluding them after verifying the private archive |
| `.github/*/logs/` | Generated modernization tooling logs | Inspect ownership before considering removal |

No deletion or relocation of originals is authorized by this plan.
