---
name: implement-api-test
description: Implement one approved API test scenario in Java using Maven, TestNG, and Rest Assured.
disable-model-invocation: true
---

Implement the API test scenario described in `$ARGUMENTS`.

## Establish the scenario

- Read the current API specification and the referenced scenario or review report. Read the HLD if supplied. Inspect the existing test code, build configuration, and test data setup before editing.
- If the referenced report or scenario ID is unavailable, proceed only if the request and specification together identify one unambiguous scenario. Report which behavior you implemented and which source was unavailable. If more than one scenario fits, ask which one to implement.
- Use the API specification as the source of expected behavior. Use the review report to identify the scenario and open questions. Use the HLD to understand how the behavior can be observed.
- If a requirement is missing or contradictory, cite the relevant sections, mark the affected assertion as pending, and continue with the parts that have a clear expected result.

## Implement the test

- Identify the preconditions, requests, expected responses, and follow-up checks. Implement only the selected scenario.
- For each request, verify the exact expected HTTP status code against the relevant operation and outcome in the specification. If the code is unspecified or conflicting, report the gap. If the review report or observed API behavior disagrees with a clearly documented code, keep the documented expectation and report the discrepancy.
- Derive expected values from the scenario inputs and the specification. For a state-changing request, verify the response and use a separate read when the scenario requires proof of persistence. Compare both results with the requested state.
- Verify that required fields are present before comparing their values. When reading a resource by ID, verify that the returned ID matches the requested ID, including in any precondition check.
- Apply timestamp checks supported by the specification. If the contract does not define timestamp precision or guarantee a strictly later value, leave that ordering assertion pending. Where the contract requires the same timestamp across responses, verify that it is present and matches.
- Use independent test data in a known initial state for scenarios that change data. If the required data is unavailable, implement against the documented setup or configuration inputs and report API execution as blocked.
- Read the base URL, credentials, and environment-specific identifiers from test configuration. Keep credentials out of source files, logs, and example commands. Document required configuration keys without their secret values.
- Record any assertion that requires an unavailable capability, such as a test-only audit reader. State what is needed to complete that assertion.

## Keep the change focused

- Use Java, Maven, TestNG, and Rest Assured. Reuse existing configuration, request helpers, and test data setup. If the project has no build setup, add the minimum Maven configuration needed for the scenario and report the versions and JDK target you selected.
- Follow project conventions. Use descriptive test names and explicit assertions. Extract helpers when they remove meaningful duplication while keeping the test flow easy to follow.
- Preserve existing test behavior and dependency and plugin versions. If a dependency addition or version change is needed in an existing project, explain why, identify the potential impact, and obtain explicit approval before applying it.

## Verify the change

- Run deterministic local checks before reviewing the diff. Compile the test code and run any formatter, linter, or static analyzer already configured in the project.
- Run the targeted API test when the test environment, credentials, and required initial data are available. If shared test code changed, run the affected existing tests when practical.
- Review the diff against the scenario and specification. Check that each assertion would catch the behavior it claims to verify. For a persisted state change, check that a successful write followed by a read of the old state would fail the test.
- Report a skipped test as skipped. If a check could not run, state the specific blocker.

## Report the result

- Name the implemented scenario, sources used, and files changed.
- For each HTTP request, list the expected status code and the specification section that defines it.
- Summarize the implemented assertions, discrepancies, and pending assertions.
- List the commands actually run and their outcomes. Report compilation, static analysis, and execution against the API separately.
