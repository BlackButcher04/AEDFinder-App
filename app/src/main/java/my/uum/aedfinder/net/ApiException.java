package my.uum.aedfinder.net;

/**
 * A failed API call, carrying the server's machine-readable error code.
 *
 * <p>The API contract (docs/ANDROID_HANDOFF.md section 2) guarantees every
 * failure is {@code {"error": {"code": ..., "message": ...}}}, and that
 * clients branch on {@code code}, never on the message text. This type is
 * that guarantee made explicit.
 */
public final class ApiException extends Exception {

    /** No HTTP response at all: DNS, refused connection, timeout. */
    public static final int NO_HTTP_RESPONSE = 0;

    /** The response was not JSON the app could parse. */
    public static final int BAD_RESPONSE = -2;

    private final String code;
    private final int httpStatus;

    public ApiException(String code, String message, int httpStatus) {
        super(message);
        this.code = code;
        this.httpStatus = httpStatus;
    }

    public String code() {
        return code;
    }

    public int httpStatus() {
        return httpStatus;
    }

    /** True when the request never reached the server. */
    public boolean isNetworkFailure() {
        return httpStatus == NO_HTTP_RESPONSE;
    }

    /** True when retrying the same request could plausibly succeed. */
    public boolean isRetryable() {
        return httpStatus == NO_HTTP_RESPONSE || httpStatus >= 500;
    }
}
