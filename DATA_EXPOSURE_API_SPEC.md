# Data Exposure Findings API

Interview simulation · Candidate handout · Revision 0.1

This fictional service is inspired by data security and exposure management products. The API and requirements below are exercise material.

## 1. Product goal

Security analysts need to see files flagged as externally shared or publicly accessible, track their review, and record remediation decisions. An upstream scanner produces findings. This API provides the analyst-facing workflow and does not change file permissions.

## 2. Data model

| Field | Meaning |
| --- | --- |
| `id` | Opaque finding identifier |
| `assetName` | Display name of the affected file |
| `exposure` | `EXTERNAL` or `PUBLIC` |
| `severity` | `MEDIUM`, `HIGH`, or `CRITICAL`, assigned upstream |
| `status` | `OPEN`, `ACKNOWLEDGED`, or `RESOLVED` |
| `detectedAt` | UTC timestamp in ISO 8601 format |
| `updatedAt` | UTC timestamp of the last successful update, initially equal to `detectedAt` |

The service determines tenant and role from an authenticated bearer token. Each finding belongs to exactly one tenant. Every response containing a finding returns the fields listed above.

## 3. List findings

`GET /v1/findings`

Both viewers and analysts can list findings for their own tenant. Optional `severity` and `status` query parameters each accept one exact, case-sensitive enum value. When both filters are supplied, both must match. Invalid enum values return `400 INVALID_FILTER`.

Results are sorted by `detectedAt` descending. The response is `200` with `items` and `nextCursor`. A request with no matches returns an empty array and a null cursor.

The optional integer `limit` defaults to 20 and must be between 1 and 100 inclusive. Invalid values return `400 INVALID_LIMIT`. Supply the previous response's opaque `nextCursor` as `cursor` to retrieve the next page. Keep filters and page size the same between requests. The last page returns a null cursor. Malformed cursors return `400 INVALID_CURSOR`.

## 4. Get a finding

`GET /v1/findings/{id}`

Both viewers and analysts can retrieve a finding in their own tenant. The response is `200` with the finding. An unknown identifier or a finding in another tenant returns `404 FINDING_NOT_FOUND`.

## 5. Update finding status

`PATCH /v1/findings/{id}/status`

Analysts can update findings in their own tenant. A viewer attempting to update an existing finding in their own tenant receives `403 FORBIDDEN`. For an analyst, an unknown identifier or a finding in another tenant returns `404 FINDING_NOT_FOUND`.

Example request:

```json
{
  "status": "RESOLVED",
  "reason": "External sharing removed"
}
```

- A new finding starts as `OPEN`. It can move from `OPEN` to `ACKNOWLEDGED`, then from `ACKNOWLEDGED` to `RESOLVED`.
- Missing or unsupported `status` returns `400 INVALID_STATUS`. Requests to skip or reverse a workflow transition return `409 INVALID_TRANSITION`. Resolved findings cannot be reopened.
- A request to resolve a finding must include a non-empty string `reason`. Missing, empty, or non-string reasons return `400 INVALID_REASON`.
- A successful transition returns `200` with the updated finding and a refreshed `updatedAt`. A subsequent GET reflects the update. The update records the actor, old status, new status, timestamp, and resolution reason when provided in an audit entry.
- A rejected update leaves the finding unchanged and creates no status-transition audit entry.
- The status update and its audit entry are committed in a single transaction. If the audit write fails, the API returns `500 AUDIT_WRITE_FAILED` and rolls back the status update. A subsequent GET returns the original `status` and `updatedAt`, and no audit entry exists for the attempted transition.

## 6. Authentication and error format

Requests with a missing, invalid, or expired token return `401 UNAUTHENTICATED`. Errors described above return JSON in this format. The code is stable and the message is human-readable.

```json
{
  "error": {
    "code": "FINDING_NOT_FOUND",
    "message": "Finding not found"
  }
}
```

## 7. Exercise environment

For the review phase, this document is the sole contract. Implementation starts once a local simulation service and seed data are available. The test suite will receive its base URL and test identities through configuration. The harness must provide independent seed data for mutable scenarios and a test-only way to observe audit entries. The audit store is not part of the public API. Record any assertion that depends on unavailable harness capabilities.

### Test data for the status update scenario

- Start each run with a fresh finding in `OPEN`.
- Use an analyst authorized to update findings in the same tenant.
- Provide the base URL, analyst token, and finding ID through test configuration.
- Update the finding to `ACKNOWLEDGED` and verify the new status with a separate GET.