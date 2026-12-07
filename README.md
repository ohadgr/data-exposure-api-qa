# Data Exposure API QA

A Java API testing project that demonstrates an AI-assisted QA workflow, from reviewing a specification to analyzing the impact of a Git change. The suite uses TestNG and Rest Assured against a local HTTP simulator.

## Run the suite

You need a JDK that can compile for Java 11 (JDK 21 was used for this exercise) and Maven. Run this command from the project root:

```bash
mvn -Dtest=FindingStatusUpdateTest test
```

Expected result: `Tests run: 2, Failures: 0, Errors: 0, Skipped: 0`.

Each test starts its own loopback simulator on a port assigned by the OS, with a fresh finding in `OPEN`. TestNG stops the simulator after each method, including when a test fails. You can run the suite repeatedly without starting a server or setting environment variables.

| Case | Action | Expected result |
| --- | --- | --- |
| **T12** | Move a finding from `OPEN` to `ACKNOWLEDGED`. | PATCH returns `200`. A separate GET returns the updated finding. |
| **T15** | Try to move a finding directly from `OPEN` to `RESOLVED` with a reason. | PATCH returns `409 INVALID_TRANSITION`. A separate GET confirms the original status and `updatedAt` are unchanged. |

## QA workflow

The [API specification](DATA_EXPOSURE_API_SPEC.md) defines expected behavior. The [spec review report](QA_SPEC_REVIEW_REPORT.md) records findings and test cases, including T12 and T15.

| Claude Code skill | Role |
| --- | --- |
| [`qa-spec-review`](.claude/skills/qa-spec-review/SKILL.md) | Review the spec, flag ambiguities and verification gaps, and document test cases. |
| [`implement-api-test`](.claude/skills/implement-api-test/SKILL.md) | Implement a selected test case and report what was verified. |
| [`review-api-test`](.claude/skills/review-api-test/SKILL.md) | Review the implementation against the contract and the selected case. |
| [`analyze-test-impact`](.claude/skills/analyze-test-impact/SKILL.md) | Map a Git diff to affected behavior and tests, distinguish a regression from an approved contract change, and report observed test results. |

### Build the test suite

```mermaid
flowchart LR
    A["API spec"] --> B["Review spec and write STD"]
    B --> C["Implement T12 and T15"]
    C --> D["Review code"]
    D --> E["Run tests and save baseline"]
```

### Analyze a Git change

```mermaid
flowchart TD
    A["Git diff + API spec + STD"] --> B["Identify and run affected tests"]
    B --> C{"How is the change classified?"}
    C --> D["Regression: keep the assertion"]
    C --> E["Approved change: propose a test update"]
    C --> F["Unclear contract: ask for clarification"]
```

## Reproduce the impact-analysis demo

1. Start with a clean working tree and a passing suite. Run `git rev-parse --short HEAD` to record the baseline commit.
2. In [`FindingsSimulator.java`](src/test/java/qa/findings/FindingsSimulator.java), change the `INVALID_TRANSITION` HTTP status from `409` to `200`. Keep the change uncommitted. Use `git diff HEAD` to confirm that the diff contains only this change.
3. In Claude Code, replace `<baseline>` with the commit hash and run:

   ```text
   /analyze-test-impact Compare commit <baseline> with the working tree. Identify affected tests, run the relevant Maven test, and report predicted and observed impact separately. Report only.
   ```

4. The expected finding is a regression against spec §5. T15 should fail because it expects `409` and receives `200`. Put `409` back in the simulator and rerun the suite to confirm both tests pass.

An earlier T12 experiment checked a different failure mode. The simulator returned `200` and `ACKNOWLEDGED` from PATCH without saving the update. The same T12 test passed in normal mode and failed on the follow-up GET in fault mode because it still read `OPEN`.

## Scope

The automated suite runs against an in-memory simulator. It demonstrates that the assertions detect the simulated regressions. Verification of the real service, its storage behavior, and audit records requires a service environment and an audit reader.
