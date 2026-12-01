package com.group12.tvsearch.sources;

/** Safe diagnostic categories; messages never include credentials, URLs or response bodies. */
public class TmdbAccessException extends RuntimeException {
    public enum Reason { AUTHENTICATION, RATE_LIMITED, TIMEOUT, NETWORK, MALFORMED_RESPONSE, ID_MISMATCH, HTTP_ERROR, INTERRUPTED }
    private final Reason reason;
    private final long responseSize;
    public TmdbAccessException(Reason reason) {
        this(reason, -1);
    }
    public TmdbAccessException(Reason reason, long responseSize) {
        super("原因=" + reason.name() + (responseSize < 0 ? "" : " 大小（字元）=" + responseSize));
        this.reason = reason;
        this.responseSize = responseSize;
    }
    public Reason reason() { return reason; }
    /** UTF-16 character count, matching the existing response limit. */
    public long responseSize() { return responseSize; }
}
