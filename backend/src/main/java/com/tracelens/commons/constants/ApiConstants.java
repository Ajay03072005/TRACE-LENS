package com.tracelens.commons.constants;

/**
 * Shared API, header, cookie, and pagination constants used across TraceLens.
 */
public final class ApiConstants {

    public static final String API_V1_PREFIX = "/api/v1";
    public static final String HEALTH_PATH = API_V1_PREFIX + "/health";
    public static final String AUTH_BASE_PATH = API_V1_PREFIX + "/auth";
    public static final String USERS_BASE_PATH = API_V1_PREFIX + "/users";
    public static final String APPLICATIONS_BASE_PATH = API_V1_PREFIX + "/applications";
    public static final String INGEST_BASE_PATH = API_V1_PREFIX + "/ingest";
    public static final String PROCESSING_BASE_PATH = API_V1_PREFIX + "/processing";

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String AUTH_TRANSPORT_HEADER = "X-Auth-Transport";
    public static final String API_KEY_HEADER = "X-TraceLens-Key";
    public static final String COOKIE_TRANSPORT = "cookie";
    public static final String MDC_REQUEST_ID = "requestId";

    public static final String API_KEY_PREFIX_BASE = "tl_live_";

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    private ApiConstants() {
    }
}
