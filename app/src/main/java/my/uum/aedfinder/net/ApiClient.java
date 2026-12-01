package my.uum.aedfinder.net;

import my.uum.aedfinder.model.Aed;
import my.uum.aedfinder.model.AlertResult;
import my.uum.aedfinder.model.AlertRow;
import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.model.Profile;
import my.uum.aedfinder.prefs.Session;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The whole API surface this client uses, over {@link HttpURLConnection}.
 *
 * <p>No Retrofit, no OkHttp: the handoff allows either, and
 * {@code HttpURLConnection} keeps the dependency list empty, which matters on
 * a build machine that cannot reach Maven. Every method throws
 * {@link ApiException} carrying the server's error code.
 *
 * <p>All methods block, so callers run them on
 * {@code AedFinderApp.io()} and marshal results back to the main thread.
 */
public final class ApiClient {

    private static final int DEFAULT_TIMEOUT_MS = 8000;

    private final Session session;

    /** Updated from /api/bootstrap; the server owns this value. */
    private volatile int timeoutMs = DEFAULT_TIMEOUT_MS;

    public ApiClient(Session session) {
        this.session = session;
    }

    // ------------------------------------------------------------ bootstrap

    /**
     * Public configuration. Never required for an SOS: if this fails the app
     * keeps {@link AppConfig#defaults()} and carries on.
     */
    public AppConfig bootstrap() throws ApiException {
        JSONObject root = request("GET", "/api/bootstrap", null, null, DEFAULT_TIMEOUT_MS);

        try {
            AppConfig config = AppConfig.fromBootstrap(root);
            this.timeoutMs = config.timeoutMs;
            return config;
        } catch (JSONException e) {
            throw new ApiException("BAD_RESPONSE", "Could not read the bootstrap config.", ApiException.BAD_RESPONSE);
        }
    }

    // ----------------------------------------------------------------- auth

    public JSONObject login(String email, String password) throws ApiException {
        JSONObject body = new JSONObject();

        try {
            body.put("email", email);
            body.put("password", password);
        } catch (JSONException e) {
            throw new ApiException("BAD_REQUEST", "Could not build the sign-in request.", ApiException.BAD_RESPONSE);
        }

        return request("POST", "/api/auth/login", body, null, timeoutMs);
    }

    public JSONObject register(String fullName, String email, String phone, String password) throws ApiException {
        return register(fullName, email, phone, password, null);
    }

    public JSONObject register(
            String fullName,
            String email,
            String phone,
            String password,
            String emergencyContact
    ) throws ApiException {
        JSONObject body = new JSONObject();

        try {
            body.put("full_name", fullName);
            body.put("email", email);
            body.put("phone_number", phone);
            body.put("password", password);
            body.put("device_label", "android");

            if (emergencyContact != null && !emergencyContact.trim().isEmpty()) {
                body.put("emergency_contact", emergencyContact.trim());
            }
        } catch (JSONException e) {
            throw new ApiException("BAD_REQUEST", "Could not build the registration request.", ApiException.BAD_RESPONSE);
        }

        return request("POST", "/api/auth/register", body, null, timeoutMs);
    }

    /** Best effort: a failed sign-out must not trap the user in a session. */
    public void logout() {
        if (session.token() == null) {
            return;
        }

        try {
            request("POST", "/api/auth/logout", new JSONObject(), session.token(), timeoutMs);
        } catch (ApiException ignored) {
            // The local token is discarded regardless by the caller.
        }
    }

    // ------------------------------------------------------------------ AEDs

    public List<Aed> nearest(double lat, double lng, int limit) throws ApiException {
        String path = String.format(
                Locale.US,
                "/api/aed/nearest?lat=%.6f&lng=%.6f&limit=%d",
                lat,
                lng,
                limit
        );

        return aedList(request("GET", path, null, null, timeoutMs));
    }

    public List<Aed> search(double lat, double lng, String query) throws ApiException {
        String path = String.format(
                Locale.US,
                "/api/aed/search?lat=%.6f&lng=%.6f&q=%s",
                lat,
                lng,
                encode(query == null ? "" : query)
        );

        return aedList(request("GET", path, null, null, timeoutMs));
    }

    /**
     * UC_11 profile: the signed-in user's account and emergency information.
     *
     * <p>The update is sent as POST because {@code HttpURLConnection} rejects
     * PATCH off Android; the server accepts both.
     */
    public Profile profile() throws ApiException {
        return Profile.fromJson(request("GET", "/api/profile", null, session.token(), timeoutMs));
    }

    public Profile updateProfile(JSONObject patch) throws ApiException {
        return Profile.fromJson(request("POST", "/api/profile", patch, session.token(), timeoutMs));
    }

    // ---------------------------------------------------------------- alerts

    /**
     * UC_02 Trigger_Alert.
     *
     * @param accuracyM null for a manual zone, where no metre value exists.
     *                  The server rejects anything worse than
     *                  {@code api.min_accuracy_m} (100 m), so a bad fix must
     *                  be caught before this call, not after.
     * @param phone     required when {@code token} is null (guest bystander).
     */
    public AlertResult createAlert(
            double lat,
            double lng,
            Integer accuracyM,
            String incidentType,
            String phone
    ) throws ApiException {
        return createAlert(lat, lng, accuracyM, incidentType, phone, null);
    }

    public AlertResult createAlert(
            double lat,
            double lng,
            Integer accuracyM,
            String incidentType,
            String phone,
            String remarks
    ) throws ApiException {
        JSONObject body = new JSONObject();

        try {
            body.put("latitude", lat);
            body.put("longitude", lng);

            if (accuracyM != null) {
                body.put("accuracy_m", accuracyM.intValue());
            }

            body.put("incident_type", incidentType);

            if (phone != null && !phone.trim().isEmpty()) {
                body.put("reporter_phone", phone.trim());
            }

            if (remarks != null && !remarks.trim().isEmpty()) {
                body.put("remarks", remarks.trim());
            }

            body.put("device_time", deviceTime());
        } catch (JSONException e) {
            throw new ApiException("BAD_REQUEST", "Could not build the alert request.", ApiException.BAD_RESPONSE);
        }

        JSONObject root = request("POST", "/api/alerts", body, session.token(), timeoutMs);

        return AlertResult.fromJson(root);
    }

    /**
     * UC_04 poll. Requires a token, and the reporter may only read their own
     * alert — which is why a guest report cannot be followed live.
     */
    public JSONObject alert(long alertId) throws ApiException {
        return request("GET", "/api/alerts/" + alertId, null, session.token(), timeoutMs);
    }

    /**
     * UC_04 list: the signed-in reporter's own alerts, newest first.
     *
     * <p>Guests have no token and their reports carry no reporter id, so this
     * can never return somebody else's alert — and it returns nothing for a
     * guest at all.
     */
    public List<AlertRow> myAlerts() throws ApiException {
        JSONObject root = request("GET", "/api/alerts", null, session.token(), timeoutMs);
        JSONArray array = root.optJSONArray("alerts");
        List<AlertRow> rows = new ArrayList<>();

        if (array == null) {
            return rows;
        }

        for (int i = 0; i < array.length(); i++) {
            JSONObject entry = array.optJSONObject(i);

            if (entry != null) {
                rows.add(AlertRow.fromJson(entry));
            }
        }

        return rows;
    }

    // -------------------------------------------------------------- plumbing

    private List<Aed> aedList(JSONObject root) throws ApiException {
        JSONArray array = root.optJSONArray("aed");
        List<Aed> out = new ArrayList<>();

        if (array == null) {
            return out;
        }

        for (int i = 0; i < array.length(); i++) {
            JSONObject entry = array.optJSONObject(i);

            if (entry != null) {
                out.add(Aed.fromJson(entry));
            }
        }

        return out;
    }

    private JSONObject request(
            String method,
            String path,
            JSONObject body,
            String token,
            int timeout
    ) throws ApiException {
        HttpURLConnection connection = null;
        String text = "";

        try {
            URL url = new URL(session.baseUrl() + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setRequestProperty("Accept", "application/json");

            if (token != null) {
                connection.setRequestProperty("Authorization", "Bearer " + token);
            }

            if (body != null) {
                byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setFixedLengthStreamingMode(payload.length);

                try (OutputStream out = connection.getOutputStream()) {
                    out.write(payload);
                }
            }

            int status = connection.getResponseCode();
            InputStream stream = (status >= 400) ? connection.getErrorStream() : connection.getInputStream();
            text = readFully(stream);

            if (status >= 400) {
                throw parseError(text, status);
            }

            return text.isEmpty() ? new JSONObject() : new JSONObject(text);
        } catch (ApiException e) {
            throw e;
        } catch (JSONException e) {
            throw new ApiException(
                    "NOT_JSON",
                    htmlHint(text, session.baseUrl()),
                    ApiException.BAD_RESPONSE
            );
        } catch (IOException e) {
            throw new ApiException(
                    "NETWORK",
                    "Could not reach " + session.baseUrl() + ". Check the server and try again.",
                    ApiException.NO_HTTP_RESPONSE
            );
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    /**
     * A 200 response that is not JSON almost always means the base URL points
     * at a page rather than the API — the classic case being a pasted
     * {@code /portal/login} link, which the portal answers with HTML and a
     * success status. Say that, instead of "could not read".
     */
    private static String htmlHint(String body, String baseUrl) {
        boolean html = body != null
                && (body.trim().startsWith("<") || body.toLowerCase(Locale.UK).contains("<html"));

        if (html) {
            return "The server answered with a web page, not JSON. Set the Server address to the "
                    + "origin only, e.g. https://your-host (without /portal/login). Currently: " + baseUrl;
        }

        return "The server sent a response this app could not read.";
    }

    /**
     * Turns the error envelope into an exception. Branching on {@code code}
     * is the contract; the message is only ever shown to a human.
     */
    private ApiException parseError(String text, int status) {
        try {
            JSONObject root = new JSONObject(text);
            JSONObject error = root.optJSONObject("error");

            if (error != null) {
                return new ApiException(
                        error.optString("code", "SERVER_ERROR"),
                        error.optString("message", "The request failed."),
                        status
                );
            }
        } catch (JSONException ignored) {
            // Non-JSON error page (a proxy, for example). Fall through.
        }

        return new ApiException("SERVER_ERROR", "The request failed with HTTP " + status + ".", status);
    }

    private static String readFully(InputStream stream) throws IOException {
        if (stream == null) {
            return "";
        }

        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;

            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }

            return buffer.toString("UTF-8");
        }
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return "";
        }
    }

    /** ISO-8601 in UTC; the server accepts it for {@code device_time}. */
    private static String deviceTime() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));

        return format.format(new Date());
    }
}
