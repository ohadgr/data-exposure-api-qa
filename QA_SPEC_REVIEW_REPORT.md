# QA Spec Review: Data Exposure Findings API

## 1. Sources reviewed

| Document | Path | Version / freshness |
| --- | --- | --- |
| API spec | [`DATA_EXPOSURE_API_SPEC.md`](DATA_EXPOSURE_API_SPEC.md) | Revision 0.1, GitHub `main` file blob `2c505b7a2859416061d9cd505c49b524094a12f5`. |
| HLD | Not supplied | Design-dependent questions remain open where applicable. |

The API specification is the contract for this review. The test matrix preserves the existing case IDs.

## 2. Prioritized findings

Priority: **P1** blocks test design or risks a security or data-integrity defect. **P2** leaves an expected result open. **P3** is minor or an inconsistency.

### Resolved contract finding

**F1. Audit-write failure and rollback (§5)**
- Contract: the status update and audit entry commit together. If the audit write fails, the API returns `500 AUDIT_WRITE_FAILED`, rolls back the update, and leaves no audit entry for the attempted transition.
- Affected test: T23. The expected result is defined. Execution requires audit-write fault injection and a test-only audit reader.

### P1

**F2. Concurrent updates to the same finding are unspecified (§5)**
- Affected tests:
  - Two analysts send `OPEN→ACKNOWLEDGED` at the same time.
  - One analyst sends `ACKNOWLEDGED→RESOLVED` while another sends a conflicting update.
- Spec gap: the spec doesn't say which request wins. It doesn't say whether the loser gets `409 INVALID_TRANSITION` or `200`. It doesn't say how many audit entries should exist or whether `updatedAt` is monotonic.
- Question: What responses, final state and audit entries are expected when two valid requests race? Is there optimistic locking, such as an ETag or version field?
- Who: **Engineering**

**F3. Retry after timeout and idempotency are unspecified (§5)**
- Affected tests: re-sending an identical PATCH, such as `OPEN→ACKNOWLEDGED`, after a client timeout.
- Spec gap: a replay of an already-applied transition looks like "reverse or skip", which returns `409 INVALID_TRANSITION`. A client that timed out can't tell whether its first request applied. The spec doesn't mention an idempotency key.
- Question: Should a replay of the same transition return `200` with no new audit entry or `409`? Is an idempotency key supported?
- Who: **Product** for the intended behavior, then **Engineering**.

**F4. Same-status request is ambiguous (§5)**
- Affected tests: `OPEN→OPEN`, `ACKNOWLEDGED→ACKNOWLEDGED`, `RESOLVED→RESOLVED`.
- Spec gap: these are neither skips nor reversals, so it's unclear whether they return `409 INVALID_TRANSITION`.
- Question: Do same-status requests return `409`, or are they a no-op `200`?
- Who: **Product**

**F5. Validation and authorization precedence for PATCH is unspecified (§5, §6)**
- Affected tests: any request that fails more than one check. Examples:
  - A viewer sends an invalid status.
  - A viewer targets a finding in another tenant.
  - A viewer targets an unknown ID.
  - An analyst sends an invalid status to an unknown ID.
- Spec gap: §5 specifies `403 FORBIDDEN` only for a viewer on an existing finding in their own tenant. For a viewer on an unknown ID or another tenant's finding, the response is undefined. It might be `403` or `404`. A `403` would leak that the finding exists in another tenant.
- Question: What is the order of checks (auth, role, existence, body validation, transition)? What does a viewer get for unknown and cross-tenant IDs?
- Who: **Product** and **Engineering**

**F6. The resolution reason can't be verified from the API (§5)**
- Affected tests: "the audit entry records the actor, old status, new status, timestamp and reason".
- Spec gap: the finding schema (§2) has no `reason` field and no endpoint exposes audit entries. §7 promises a test-only way to observe audit entries but doesn't define its shape. The response doesn't show who resolved a finding or why.
- Questions:
  - Should analysts and viewers be able to see the resolution reason and actor? (**Product**)
  - What is the test-only audit access interface, its fields, and its timestamp format? (**Engineering**)

### P2

**F7. Is `reason` allowed or ignored on non-resolve transitions? (§5)**
- The spec says "resolution reason when provided". It doesn't say whether a `reason` on `OPEN→ACKNOWLEDGED` is accepted, ignored or rejected.
- Affected tests: ACKNOWLEDGED with a reason, and ACKNOWLEDGED with an invalid reason type such as `123`.
- Is `INVALID_REASON` validated only on resolve?
- Who: **Product**

**F8. The spec doesn't define `reason` further (§5)**
- There is no maximum length, whitespace-only handling or Unicode and trimming rule.
- "Non-empty" could mean `"   "` is valid.
- Who: **Product**

**F9. Precedence of `INVALID_STATUS`, `INVALID_REASON`, `INVALID_TRANSITION` and 404 (§5)**
- Affected tests:
  - `RESOLVED` with no reason on a finding that is currently `OPEN`.
  - A missing status together with a bad reason.
  - A request to reopen a `RESOLVED` finding.
- The spec doesn't say whether 400 or 409 comes first. It doesn't say whether the check is on the body or on the state.
- "Resolved findings cannot be reopened" is covered by "reverse", so the spec may be redundant.
- Who: **Engineering**

**F10. PATCH request body edge cases are unspecified (§5, §6)**
- Not covered:
  - Malformed JSON.
  - A wrong `Content-Type`.
  - An empty body.
  - Unknown extra fields.
  - Status in lowercase.
- The error code for malformed JSON isn't defined, so it's unclear whether it's `INVALID_STATUS`.
- Who: **Engineering**

**F11. Pagination edge cases (§3)**
- Findings sharing the same `detectedAt` have no tie-breaker. Pages may duplicate or skip items.
- It's unclear whether a mutation or a new finding between pages affects the cursor.
- "Keep filters and page size the same" doesn't say what happens if they change: `400 INVALID_CURSOR`, or ignored?
- Whether a cursor is bound to a tenant or token is unspecified. This is a security question: can another tenant's cursor be replayed?
- Is the cursor opaque and stable? How long does it live? Does an expired cursor return `INVALID_CURSOR`?
- Who: **Engineering**

**F12. Filters and `limit` input validation (§3)**
- Empty values (`?status=`), repeated parameters (`status=OPEN&status=HIGH`), non-integer `limit` (`1.5`, `abc`), and `0` or `101` are not defined.
- It's unclear whether these return `INVALID_FILTER` or `INVALID_LIMIT`.
- Is an unknown query parameter ignored or rejected?
- Is `exposure` filtering intended? It's a model field with no filter.
- Who: **Product** and **Engineering**

**F13. The 401 and error format are underspecified (§6)**
- It's unclear whether `401` applies to all endpoints.
- A valid token with an unknown role or tenant has no defined response.
- It's unclear whether 401 takes precedence over 404 and 400 on all endpoints.
- "Errors described above" use the JSON format. It isn't stated whether unlisted errors (5xx, 404 for an unknown route, 405) use it too.
- Who: **Engineering**

### P3

**F14. The `id` format is unspecified (§2, §4)**
- It's described as "opaque". A malformed ID, such as an empty or very long string or special characters, may return `404` or `400`.
- Who: **Engineering**

**F15. Redundant or unclear fields (§2)**
- `updatedAt` is described as "the last successful update", initially equal to `detectedAt`. It's unclear whether "update" covers upstream scanner changes to severity or exposure.
- `severity` is "assigned upstream". Can it change later? Is it immutable through this API?
- The timestamp format doesn't state precision, or whether `Z` is required.
- There's no `actor` or `reason` on the finding (see F6).
- Who: **Product**

**F16. No example response is given for any endpoint (§3–§5)**
- I couldn't check example values against types, or check that a complete example includes all required fields.
- The request example in §5 is valid. It's an `ACKNOWLEDGED→RESOLVED` transition with a valid reason, but the spec doesn't say what state the finding starts in.
- Consider adding example responses for `200`, an empty list and an error.
- Who: **Product**

**F17. Missing endpoints and rules the goal implies (§1)**
- There is no creation API. The "upstream scanner" ingest path isn't in scope.
- That means tests need seed data (§7 covers this).
- Sorting by `detectedAt` has no tie-breaker (see F11).
- Who: **Engineering**

**F18. Authorization table is incomplete (§3–§5)**
- Documented denial behavior: viewer on PATCH, own tenant, existing finding returns `403 FORBIDDEN`. Cross-tenant and unknown IDs return `404 FINDING_NOT_FOUND`.
- Not documented: viewer on PATCH for unknown or cross-tenant IDs (F5). Other roles are not defined.
- The behavior for a user with no tenant or role isn't stated.
- Who: **Product**

## 3. Test scenarios ready to design

### Ready (contract-supported)

| # | Preconditions | Action | Expected result |
| --- | --- | --- | --- |
| T1 | Analyst token, tenant A has findings | `GET /v1/findings` | `200`, `items` sorted by `detectedAt` descending, `nextCursor` present. Items contain all §2 fields. Only tenant A findings appear. |
| T2 | Viewer token, tenant A | `GET /v1/findings` | `200`, as above. |
| T3 | Findings of mixed severity and status | `GET ?severity=HIGH`, `?status=OPEN`, and both | Only matching items. Both filters apply together (AND). |
| T4 | Any list request | `?severity=high`, `?status=INVALID` | `400 INVALID_FILTER` with the error format from §6. |
| T5 | No matching findings | `GET ?severity=CRITICAL&status=RESOLVED` | `200`, `items: []`, `nextCursor: null`. |
| T6 | More than 20 findings | `GET` with no limit | 20 items. |
| T7 | Any list request | `limit=1`, `limit=100`; `limit=0`, `limit=101` | `1` and `100` succeed. `0` and `101` return `400 INVALID_LIMIT`. |
| T8 | More than 1 page of findings | Follow `nextCursor` until null | No duplicates or gaps with an unchanged data set and the same filters and limit. The last page has `nextCursor: null`. |
| T9 | Any list request | `cursor=garbage` | `400 INVALID_CURSOR`. |
| T10 | Finding in tenant A | A analyst and viewer in tenant A `GET /v1/findings/{id}` | `200`, all fields present. |
| T11 | Finding in tenant B | Tenant A user `GET /v1/findings/{id}`, and an unknown ID | `404 FINDING_NOT_FOUND`. |
| T12 | Independent `OPEN` finding | Analyst `PATCH` with `ACKNOWLEDGED`, then `GET` the same finding | `200`, `status=ACKNOWLEDGED`, and refreshed `updatedAt` per §5. The GET reflects the update and returns the same `updatedAt` as PATCH. Strict timestamp ordering is unspecified. The audit entry records the actor, old and new status, and timestamp (**needs harness audit access**). |
| T13 | Independent `ACKNOWLEDGED` finding | Analyst `PATCH` with `RESOLVED` and a non-empty `reason` | `200`, `status=RESOLVED`. The audit entry includes the reason (**harness**). |
| T14 | `ACKNOWLEDGED` finding | `PATCH RESOLVED` with a missing, empty or non-string reason | `400 INVALID_REASON`. The finding is unchanged, with no audit entry (**harness**). |
| T15 | `OPEN` finding | `PATCH RESOLVED` with a valid reason (skip) | `409 INVALID_TRANSITION`. Unchanged, no audit entry. |
| T16 | `ACKNOWLEDGED` finding | `PATCH OPEN` (reverse) | `409 INVALID_TRANSITION`, unchanged. |
| T17 | `RESOLVED` finding | `PATCH OPEN` or `ACKNOWLEDGED` | `409 INVALID_TRANSITION`, unchanged. |
| T18 | Any finding | `PATCH` with a missing status, or `status: "DONE"` | `400 INVALID_STATUS`, unchanged. |
| T19 | Viewer token, existing finding in own tenant | `PATCH` | `403 FORBIDDEN`, unchanged, no audit entry (**harness**). |
| T20 | Analyst, tenant A | `PATCH` on a tenant B finding, and on an unknown ID | `404 FINDING_NOT_FOUND`, and tenant B's finding is unchanged. |
| T21 | No, invalid or expired token | Call each endpoint | `401 UNAUTHENTICATED`. |
| T22 | Rejected requests | Check the response body | The body matches the §6 `error.code` and `error.message` shape. |

### Contract-defined, blocked on harness capabilities

| # | Preconditions | Action | Expected result | Finding |
| --- | --- | --- | --- | --- |
| T23 | Independent `OPEN` finding, audit-write fault injection and a test-only audit reader | Capture the original finding, force audit-write failure during a valid `PATCH` to `ACKNOWLEDGED`, then read the finding and audit store | `500 AUDIT_WRITE_FAILED` with the §6 error format. The subsequent GET returns the original `status` and `updatedAt`. No audit entry exists for the attempted transition. | F1 |

### Open (blocked on findings)

| # | Preconditions | Action | Expected result | Finding |
| --- | --- | --- | --- | --- |
| T24 | An `OPEN` finding | Two analysts `PATCH ACKNOWLEDGED` at the same time | **Open**: responses, one or two audit entries, `updatedAt` | F2 |
| T25 | An `ACKNOWLEDGED` finding | Concurrent `RESOLVED` requests with different reasons | **Open**: which reason is stored | F2 |
| T26 | A finding already acknowledged by request 1 | Replay the same `PATCH` | **Open**: `200` or `409`, and the number of audit entries | F3 |
| T27 | Any finding | Same-status `PATCH` | **Open** | F4 |
| T28 | Viewer, unknown or cross-tenant ID | `PATCH` | **Open**: `403` or `404` | F5, F18 |
| T29 | Viewer, invalid body on an own-tenant finding | `PATCH` | **Open**: `403` or `400` | F5 |
| T30 | `OPEN` finding | `PATCH ACKNOWLEDGED` with a `reason`, valid or not | **Open**: accepted, ignored or rejected; whether it is audited | F7 |
| T31 | `ACKNOWLEDGED` finding | `PATCH RESOLVED` with a whitespace-only or very long reason | **Open** | F8 |
| T32 | `OPEN` finding | `PATCH RESOLVED` with no reason | **Open**: `400 INVALID_REASON` or `409 INVALID_TRANSITION` | F9 |
| T33 | Any finding | Malformed JSON or an empty body | **Open**: error code | F10 |
| T34 | Findings with identical `detectedAt` | Paginate | **Open**: order, and no duplicates across pages | F11 |
| T35 | A cursor from one tenant, or changed filters and limit | Reuse the cursor | **Open** | F11 |
| T36 | List request | Repeated or empty parameters, `limit=abc` | **Open**: which error code | F12 |
| T37 | Token with an unknown role or tenant | Any call | **Open** | F13, F18 |
| T38 | Resolved finding | Where can the reason be seen? | **Open** | F6 |

### Harness capabilities needed (§7)

- Independent seed data per mutable test: T12–T20.
- A test-only audit reader: T12–T14, T19, T23–T26, T30, T38.
- Fault injection for the audit store: T23. Not promised in §7.
- At least two tenants, and viewer and analyst identities in each.
- Control over `detectedAt` for ties (T34) and for more than 100 findings (T6–T8).

Because there is no HLD, F2, F11 and F13 may also be answered by the design. Please share it if one exists.
