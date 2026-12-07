---
name: review-api-test
description: Review an API test against the specification and report actionable findings.
disable-model-invocation: true
---

Review the files or diff described in `$ARGUMENTS`.

- Read the API specification, the relevant test cases from the review report, and the test code and fixtures.
- Check that the assertions verify the documented status codes, response fields, and state changes. Look for tests that could pass despite incorrect behavior or fail despite correct behavior.
- Check test isolation, setup, and cleanup. Run the relevant tests when feasible and report the actual result, including skipped tests.
- Report findings in priority order, with file and line references, the risk, and a suggested fix. Do not edit project files.
