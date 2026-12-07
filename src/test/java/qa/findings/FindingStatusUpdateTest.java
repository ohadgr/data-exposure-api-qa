package qa.findings;

import static io.restassured.RestAssured.given;

import io.restassured.builder.RequestSpecBuilder;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.io.IOException;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;
import org.testng.asserts.SoftAssert;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertNotNull;

/**
 * Status update scenario: an analyst moves an OPEN finding to ACKNOWLEDGED (spec sections 5 and 7).
 *
 * <p>PATCH /v1/findings/{id}/status success -> 200 (spec section 5, "A successful transition returns 200").
 * <p>GET /v1/findings/{id} -> 200 (spec section 4).
 *
 * <p>PENDING (needs a test-only audit store reader, spec sections 5 and 7): the audit entry with actor,
 * old status OPEN, new status ACKNOWLEDGED and timestamp is not asserted here.
 */
public class FindingStatusUpdateTest {

    private static final String OPEN = "OPEN";
    private static final String ACKNOWLEDGED = "ACKNOWLEDGED";
    private static final String[] FINDING_FIELDS =
            {"id", "assetName", "exposure", "severity", "status", "detectedAt", "updatedAt"};

    private FindingsSimulator simulator;
    private RequestSpecification spec;
    private String findingId;

    /** Fresh simulator per test method: new instance, new OPEN finding, OS-assigned loopback port. */
    @BeforeMethod
    public void startSimulator() throws IOException {
        simulator = FindingsSimulator.start(0, false);
        findingId = FindingsSimulator.FINDING_ID;
        spec = new RequestSpecBuilder()
                .setBaseUri("http://127.0.0.1:" + simulator.port())
                .setContentType(ContentType.JSON)
                .addHeader("Authorization", "Bearer " + FindingsSimulator.TOKEN)
                .build();
    }

    @AfterMethod(alwaysRun = true)
    public void stopSimulator() {
        if (simulator != null) {
            simulator.stop();
            simulator = null;
        }
    }

    @Test(description = "Analyst PATCH OPEN -> ACKNOWLEDGED returns 200 and a separate GET shows the persisted status")
    public void analystAcknowledgesOpenFinding_statusIsPersisted() {
        // Precondition: the seeded finding is OPEN (spec sections 4 and 7).
        Response before = given().spec(spec).get("/v1/findings/{id}", findingId);
        assertEquals(before.statusCode(), 200, "precondition GET status code (spec section 4)");
        assertFindingFieldsPresent(before, "precondition GET");
        assertEquals(before.jsonPath().getString("id"), findingId, "precondition GET id");
        assertEquals(before.jsonPath().getString("status"), OPEN,
                "precondition: seeded finding must start as OPEN");
        Instant detectedAt = timestamp(before, "detectedAt", "precondition GET");
        assertEquals(timestamp(before, "updatedAt", "precondition GET"), detectedAt,
                "initially updatedAt equals detectedAt (spec section 2)");

        // Action: PATCH to ACKNOWLEDGED.
        Response patch = given().spec(spec)
                .body("{\"status\":\"" + ACKNOWLEDGED + "\"}")
                .patch("/v1/findings/{id}/status", findingId);
        assertEquals(patch.statusCode(), 200, "PATCH status code (spec section 5)");
        assertFindingAcknowledged(patch, detectedAt, "PATCH response");
        Instant updatedAtFromPatch = timestamp(patch, "updatedAt", "PATCH response");

        // Separate GET verifies persistence.
        Response after = given().spec(spec).get("/v1/findings/{id}", findingId);
        assertEquals(after.statusCode(), 200, "follow-up GET status code (spec section 4)");
        assertFindingAcknowledged(after, detectedAt, "follow-up GET");
        assertEquals(timestamp(after, "updatedAt", "follow-up GET"), updatedAtFromPatch,
                "GET updatedAt matches the value returned by PATCH (spec section 5: GET reflects the update)");

        // PENDING: updatedAt strictly later than detectedAt. Spec sections 2 and 5 say "refreshed" but define
        // no timestamp precision or strict ordering, so this ordering is not asserted.
    }

    /**
     * T15: skipping a workflow step (OPEN -> RESOLVED) is rejected with 409 INVALID_TRANSITION and leaves the
     * finding unchanged (spec section 5).
     *
     * <p>PENDING (needs a test-only audit store reader, spec sections 5 and 7): "no status-transition audit
     * entry is created" is not asserted here.
     */
    @Test(description = "Analyst PATCH OPEN -> RESOLVED (skip) with a valid reason returns 409 INVALID_TRANSITION and leaves the finding unchanged")
    public void analystSkipsToResolved_isRejectedAndFindingUnchanged() {
        // Precondition: the seeded finding is OPEN (spec sections 4 and 7).
        Response before = given().spec(spec).get("/v1/findings/{id}", findingId);
        assertEquals(before.statusCode(), 200, "precondition GET status code (spec section 4)");
        assertFindingFieldsPresent(before, "precondition GET");
        assertEquals(before.jsonPath().getString("id"), findingId, "precondition GET id");
        assertEquals(before.jsonPath().getString("status"), OPEN,
                "precondition: seeded finding must start as OPEN");
        Instant updatedAtBefore = timestamp(before, "updatedAt", "precondition GET");

        // Action: skip ACKNOWLEDGED and go straight to RESOLVED, with a valid reason so that only the
        // transition (not INVALID_REASON) can be the cause of the rejection.
        Response patch = given().spec(spec)
                .body("{\"status\":\"RESOLVED\",\"reason\":\"External sharing removed\"}")
                .patch("/v1/findings/{id}/status", findingId);
        assertEquals(patch.statusCode(), 409, "PATCH status code (spec section 5: skip -> 409)");
        assertEquals(patch.jsonPath().getString("error.code"), "INVALID_TRANSITION",
                "PATCH error code (spec sections 5 and 6)");

        // Separate GET verifies the finding is unchanged.
        Response after = given().spec(spec).get("/v1/findings/{id}", findingId);
        assertEquals(after.statusCode(), 200, "follow-up GET status code (spec section 4)");
        assertFindingFieldsPresent(after, "follow-up GET");
        assertEquals(after.jsonPath().getString("id"), findingId, "follow-up GET id");
        SoftAssert soft = new SoftAssert();
        soft.assertEquals(after.jsonPath().getString("status"), OPEN,
                "status unchanged after rejected update (spec section 5)");
        soft.assertEquals(timestamp(after, "updatedAt", "follow-up GET"), updatedAtBefore,
                "updatedAt unchanged after rejected update (spec section 5)");
        soft.assertAll();
    }

    private void assertFindingFieldsPresent(Response response, String label) {
        for (String field : FINDING_FIELDS) {
            assertNotNull(response.jsonPath().get(field), label + " is missing field " + field);
        }
    }

    private void assertFindingAcknowledged(Response response, Instant expectedDetectedAt, String label) {
        assertFindingFieldsPresent(response, label);
        Instant detectedAt = timestamp(response, "detectedAt", label);
        timestamp(response, "updatedAt", label);
        SoftAssert soft = new SoftAssert();
        soft.assertEquals(response.jsonPath().getString("id"), findingId, label + " id");
        soft.assertEquals(response.jsonPath().getString("status"), ACKNOWLEDGED, label + " status");
        soft.assertEquals(detectedAt, expectedDetectedAt, label + " detectedAt unchanged");
        soft.assertAll();
    }

    /** Parses an ISO 8601 UTC timestamp field (spec section 2) so values compare as instants, not strings. */
    private Instant timestamp(Response response, String field, String label) {
        String raw = response.jsonPath().getString(field);
        assertNotNull(raw, label + " is missing field " + field);
        OffsetDateTime parsed;
        try {
            parsed = OffsetDateTime.parse(raw);
        } catch (DateTimeParseException e) {
            throw new AssertionError(label + " " + field + " is not an ISO 8601 timestamp: " + raw, e);
        }
        assertEquals(parsed.getOffset(), ZoneOffset.UTC, label + " " + field + " must be UTC (spec section 2)");
        return parsed.toInstant();
    }
}
