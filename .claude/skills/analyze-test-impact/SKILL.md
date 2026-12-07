---
name: analyze-test-impact
description: Map a Git diff to the API spec and existing tests, and report which tests are affected and what to do about each.
disable-model-invocation: true
---

Analyze the test impact of the change described in `$ARGUMENTS`.

`$ARGUMENTS` must give a Git baseline (commit, tag, or branch) and a comparison target: either a commit or the working tree (for example `ca0b2a5 working-tree` or `ca0b2a5 HEAD`). If either is missing or does not resolve with `git rev-parse --verify`, ask for it. Do not guess a baseline.

This skill reports only. Do not edit tests, source, specification, or review report unless the user explicitly asks for changes after reading the report.

## Resolve and refresh sources

- Read `DATA_EXPOSURE_API_SPEC.md` and `QA_SPEC_REVIEW_REPORT.md` in full at the start of every run. Report their paths and the revision used, and any uncommitted changes to them.
- Treat the spec as the authority on expected behavior. Use the review report to find known gaps, open questions, and scenario IDs. The report never overrides the spec.
- If a spec file is itself part of the diff, say so. Judge the change against the spec at the comparison target, and keep the baseline spec for comparison to identify what changed.

## Inspect the diff

- For a commit target, use `git diff <baseline> <target>`. For the working tree, use `git diff <baseline>` and also list untracked files with `git status --porcelain`, since `git diff` omits them.
- List every changed file. Separate production or simulator code, test code, build configuration, and documentation.
- For each change, describe in one sentence the behavior that changed: status codes, response fields, validation, transitions, authorization, audit entries, or error format.
- Do not infer behavior from names or commit messages alone. Read the changed code.

## Map behavior to spec and tests

- For each changed behavior, find the governing spec section and the existing tests that exercise it. Search the test sources for the relevant endpoints, status codes, error codes, fields, and test data.
- Check that each candidate test's assertions actually cover the changed behavior. A test that only touches the endpoint is not necessarily affected.
- Note changed behavior with no covering test, and changed tests with no corresponding behavior change.

## Classify each affected behavior

Assign exactly one classification, and cite the spec text that supports it:

- **Regression.** The new behavior contradicts the current spec. Flag it as a regression and preserve the existing assertion. Do not propose weakening the test.
- **Approved change.** The spec documents the new behavior, and the existing assertion expects the old one. Propose the specific test update, naming the assertion and the new expected value, with the spec section that defines it.
- **Insufficient evidence.** The spec is silent or ambiguous, or the review report lists the behavior as an open finding. State exactly what needs clarification, who should answer (Product or Engineering, following the review report's convention), and keep the existing assertion until it is answered.
- **Not affected.** Include only when a reader might expect impact. Say why.

A newer edit alone does not make a behavior approved. If the spec and the review report disagree, cite both and ask which governs.

## Run the relevant tests

- Pick the narrowest Maven invocation that covers the affected tests, for example `mvn test -Dtest=ClassName#method`.
- If the comparison target is a commit, including `HEAD`, run the tests in a temporary detached Git worktree checked out at that exact commit. Remove the temporary worktree afterward. If the target is `working-tree`, run the tests in the current working tree.
- Run only when feasible: the build resolves, and any required simulator, base URL, or credentials are available. Read configuration from the project's test configuration and do not print secrets.
- If the run is not feasible, say which blocker prevented it. Do not substitute reasoning for an observed result.
- Record the exact command, exit status, and the pass, fail, and skip counts. Quote failing assertion messages.

## Report format

1. **Sources and range.** Baseline, target, spec and report revisions, and the changed-file list.
2. **Predicted impact.** A table with one row per affected behavior: changed file, spec section, affected test, classification, recommended action. Follow it with the details for regressions and open questions.
3. **Observed result.** Command run and outcome, reported separately from the prediction.
4. **Comparison.** Where the observed result disagrees with the prediction, say so and explain. A failing test on a behavior classified as an approved change confirms the needed update. A failing test on a regression confirms the regression. A passing test predicted to break means the prediction or the test's coverage is wrong.
5. **Next steps.** What to clarify and what changes to apply if the user asks. State that no files were modified.

## Applying changes (only on explicit request)

- Apply only the actions the user names. Update assertions only for items classified as approved changes. Never alter an assertion classified as a regression or as insufficient evidence.
- After applying, rerun the affected tests and report the result.
