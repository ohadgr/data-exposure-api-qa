___

name: qa-spec-review

description: Review an API specification for testability and identify gaps that affect test design.
disable-model-invocation: true
---

Review the API specification at `$ARGUMENTS`.
## Resolve and refresh sources

- At the start of every run, read the API specification from the supplied path or link. If an HLD is supplied, read it as well. Use the current contents of each source for this review.
- If a branch, commit, or document revision is specified, review that exact revision. For a local path, review the file as it exists in the working tree and report any uncommitted changes if Git metadata is available.
- Begin the report with `Sources reviewed`. For each document, list its path or link and any verifiable version, commit, or last-updated date. If freshness cannot be verified, say so.
- If the specification is unavailable, ask for an accessible source before reviewing. If the HLD is unavailable, continue with the specification and flag any questions that depend on the design.
- If the specification and HLD disagree, cite both sections, describe which expected behavior or test is affected, and ask which behavior should govern. A more recent edit alone does not resolve the conflict.



## Review the API contract

- For each endpoint, compare the documented behavior with the request and response schemas. Check that example values match the documented types and allowed values. For examples presented as complete, also verify that all required fields are included.
- Flag missing, unclear, or potentially redundant fields. For each finding, cite the relevant section, explain which behavior or test is affected, and ask a focused question.
- If the response alone cannot verify a promised outcome, identify what additional evidence is needed and ask how tests can access it.
- Ask Product when the expected behavior is unclear, such as whether users should be able to view the resolution reason.
- Ask Engineering when the behavior is already specified but the test needs another way to verify it, such as observing the audit entry for the resolution reason.
- For each endpoint, identify which roles can perform the action and which resources they can access. Record the documented behavior when access is denied, including the HTTP status and error code if specified. If an authorization rule or response is unspecified, flag it as a clarification question and identify the affected test case.
- If an operation changes state and writes an audit record, check what the contract guarantees when one write succeeds and the other fails. If the behavior is unspecified, ask Engineering what the API should return and what state and audit record should remain. Identify the affected test case and the expected result that needs clarification.
- For state-changing operations, check what the contract guarantees when requests update the same resource concurrently or when a client retries after a timeout. If the outcome is unspecified, ask what responses, final state, and side effects are expected, and identify the affected test cases.

## Report format

1. Sources reviewed.
2. Prioritized findings. For each finding, include the source section, the affected behavior or test, the clarification question, and who should answer it.
3. Test scenarios ready to design. Include preconditions, an action, and the expected result supported by the contract. Where the expected result is unspecified, keep it open and link the scenario to the relevant finding.
