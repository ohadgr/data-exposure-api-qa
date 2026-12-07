package qa.findings;

/**
 * Reads test configuration from system properties (-Dname=value) or, as a fallback,
 * environment variables. Credentials are never stored in source and never logged.
 *
 * <ul>
 *   <li>{@code baseUrl} / {@code BASE_URL}</li>
 *   <li>{@code analystToken} / {@code ANALYST_TOKEN}</li>
 *   <li>{@code openFindingId} / {@code OPEN_FINDING_ID} - a fresh finding in OPEN state</li>
 * </ul>
 */
final class TestConfig {

    private TestConfig() {
    }

    static String baseUrl() {
        return required("baseUrl", "BASE_URL");
    }

    static String analystToken() {
        return required("analystToken", "ANALYST_TOKEN");
    }

    static String openFindingId() {
        return required("openFindingId", "OPEN_FINDING_ID");
    }

    private static String required(String property, String env) {
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            value = System.getenv(env);
        }
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(
                    "Missing test configuration: set -D" + property + " or environment variable " + env);
        }
        return value;
    }
}
