package com.sysdesign.grpc.status;

/**
 * gRPC status codes with the HTTP status a JSON gateway maps them to (grpc-gateway, Google APIs)
 * and whether a client may retry. Errors travel in the grpc-status trailer, not the HTTP status (always 200).
 */
public enum GrpcStatus {
    OK(0, 200, false),
    CANCELLED(1, 499, false),
    UNKNOWN(2, 500, false),
    INVALID_ARGUMENT(3, 400, false),
    /** Retry only idempotent calls, and only if there is deadline left. */
    DEADLINE_EXCEEDED(4, 504, false),
    NOT_FOUND(5, 404, false),
    ALREADY_EXISTS(6, 409, false),
    PERMISSION_DENIED(7, 403, false),
    /** Quota or rate limit: retry with backoff. */
    RESOURCE_EXHAUSTED(8, 429, true),
    FAILED_PRECONDITION(9, 400, false),
    /** Concurrency conflict: retry the whole read-modify-write at a higher level. */
    ABORTED(10, 409, false),
    OUT_OF_RANGE(11, 400, false),
    UNIMPLEMENTED(12, 501, false),
    INTERNAL(13, 500, false),
    /** Transient: the canonical retryable code. */
    UNAVAILABLE(14, 503, true),
    DATA_LOSS(15, 500, false),
    UNAUTHENTICATED(16, 401, false);

    private final int code;
    private final int httpStatus;
    private final boolean retryable;

    GrpcStatus(int code, int httpStatus, boolean retryable) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.retryable = retryable;
    }

    public int code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public boolean retryable() {
        return retryable;
    }

    /**
     * What a gRPC client reports when something in between (proxy, LB, ingress) answers with a plain HTTP
     * error instead of a gRPC response. Per the gRPC spec, e.g. a 404 from a misrouted ingress becomes UNIMPLEMENTED.
     */
    public static GrpcStatus fromHttp(int httpStatus) {
        return switch (httpStatus) {
            case 400 -> INTERNAL;
            case 401 -> UNAUTHENTICATED;
            case 403 -> PERMISSION_DENIED;
            case 404 -> UNIMPLEMENTED;
            case 429, 502, 503, 504 -> UNAVAILABLE;
            default -> UNKNOWN;
        };
    }
}
