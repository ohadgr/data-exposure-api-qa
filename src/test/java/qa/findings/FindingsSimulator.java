package qa.findings;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Minimal localhost-only simulator for the T12 status-update scenario.
 * Each instance owns one in-memory finding, created as the OPEN fixture. No persistence, no audit store.
 * Tests create an instance per test method via {@link #start(int, boolean)} (port 0 = free port) and
 * {@link #stop()} it afterwards, so no state is shared between tests.
 *
 * Standalone demo: java src/test/java/qa/findings/FindingsSimulator.java [port] [--fault-t12]
 *
 * --fault-t12 (opt-in): PATCH returns the normal 200 / ACKNOWLEDGED response but does NOT
 * change the stored finding, so a later GET still returns OPEN. Default behavior is unchanged.
 */
public class FindingsSimulator {

    static final String TOKEN = "dummy-analyst-token";
    static final String FINDING_ID = "finding-001";
    static final String DETECTED_AT = "2026-01-15T09:30:00Z";

    // Mutable state, guarded by synchronized(this). Fresh OPEN finding for every instance.
    private String status = "OPEN";
    private String updatedAt = DETECTED_AT;
    private final boolean faultT12;
    private final HttpServer server;

    private FindingsSimulator(HttpServer server, boolean faultT12) {
        this.server = server;
        this.faultT12 = faultT12;
    }

    /** Starts a simulator bound to the loopback interface. Port 0 picks a free port; see {@link #port()}. */
    public static FindingsSimulator start(int port, boolean faultT12) throws IOException {
        // Loopback only: not reachable from other hosts.
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
        FindingsSimulator sim = new FindingsSimulator(server, faultT12);
        server.createContext("/v1/findings/", sim::handle);
        server.start();
        return sim;
    }

    /** The port actually bound (differs from the requested one when 0 was requested). */
    public int port() {
        return server.getAddress().getPort();
    }

    public String baseUrl() {
        return "http://127.0.0.1:" + port();
    }

    public void stop() {
        server.stop(0);
    }

    public static void main(String[] args) throws IOException {
        int port = 8080;
        boolean fault = false;
        for (String a : args) {
            if (a.equals("--fault-t12")) {
                fault = true;
            } else {
                port = Integer.parseInt(a);
            }
        }
        FindingsSimulator sim = start(port, fault);
        System.out.println("Simulator listening on " + sim.baseUrl()
                + "  finding=" + FINDING_ID + "  status=OPEN"
                + (fault ? "  FAULT MODE: PATCH will not persist" : ""));
    }

    void handle(HttpExchange ex) throws IOException {
        try {
            if (!("Bearer " + TOKEN).equals(ex.getRequestHeaders().getFirst("Authorization"))) {
                error(ex, 401, "UNAUTHENTICATED", "Missing or invalid token");
                return;
            }
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();
            String base = "/v1/findings/" + FINDING_ID;
            if (path.equals(base) && method.equals("GET")) {
                send(ex, 200, finding());
            } else if (path.equals(base + "/status") && method.equals("PATCH")) {
                patch(ex);
            } else if (path.startsWith("/v1/findings/")) {
                error(ex, 404, "FINDING_NOT_FOUND", "Finding not found");
            }
        } finally {
            ex.close();
        }
    }

    void patch(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"status\"\\s*:\\s*\"([^\"]*)\"").matcher(body);
        String requested = m.find() ? m.group(1) : null;
        if (!"OPEN".equals(requested) && !"ACKNOWLEDGED".equals(requested) && !"RESOLVED".equals(requested)) {
            error(ex, 400, "INVALID_STATUS", "Missing or unsupported status");
            return;
        }
        synchronized (this) {
            if (!"ACKNOWLEDGED".equals(requested) || !"OPEN".equals(status)) {
                // Only OPEN -> ACKNOWLEDGED is implemented for T12.
                error(ex, 409, "INVALID_TRANSITION", "Transition not allowed");
                return;
            }
            String newUpdatedAt = Instant.now().toString(); // UTC, ends with Z
            if (faultT12) {
                // Fault: report success but leave stored state untouched.
                send(ex, 200, findingJson("ACKNOWLEDGED", newUpdatedAt));
                return;
            }
            status = "ACKNOWLEDGED";
            updatedAt = newUpdatedAt;
            send(ex, 200, finding());
        }
    }

    synchronized String finding() {
        return findingJson(status, updatedAt);
    }

    static String findingJson(String status, String updatedAt) {
        return "{\"id\":\"" + FINDING_ID + "\","
                + "\"assetName\":\"customer-export.csv\","
                + "\"exposure\":\"PUBLIC\","
                + "\"severity\":\"HIGH\","
                + "\"status\":\"" + status + "\","
                + "\"detectedAt\":\"" + DETECTED_AT + "\","
                + "\"updatedAt\":\"" + updatedAt + "\"}";
    }

    static void error(HttpExchange ex, int code, String errCode, String message) throws IOException {
        send(ex, code, "{\"error\":{\"code\":\"" + errCode + "\",\"message\":\"" + message + "\"}}");
    }

    static void send(HttpExchange ex, int code, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }
}
