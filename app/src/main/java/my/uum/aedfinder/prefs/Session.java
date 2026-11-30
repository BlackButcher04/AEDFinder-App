package my.uum.aedfinder.prefs;

import android.content.Context;
import android.content.SharedPreferences;

import my.uum.aedfinder.util.Servers;

/**
 * The app's small amount of persistent state: the bearer token, who it
 * belongs to, and which server to talk to.
 *
 * <p><strong>Security note for the report:</strong> a bearer token is a
 * credential, and these are plain {@code SharedPreferences}. That is
 * adequate for a coursework demo on an unrooted device, but a real
 * deployment would use {@code EncryptedSharedPreferences} or a Keystore-held
 * key so that a backup extraction or a rooted device cannot recover it. That
 * trade-off is recorded here deliberately rather than left implicit.
 */
public final class Session {

    private static final String FILE = "aedfinder_session";

    private static final String KEY_TOKEN = "token";
    private static final String KEY_NAME = "full_name";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_BASE_URL = "base_url";

    private final SharedPreferences prefs;
    private final String defaultBaseUrl;

    public Session(Context context) {
        Context app = context.getApplicationContext();
        this.prefs = app.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        this.defaultBaseUrl = app.getString(my.uum.aedfinder.R.string.default_base_url);
    }

    // ---------------------------------------------------------------- auth

    public String token() {
        return emptyToNull(prefs.getString(KEY_TOKEN, null));
    }

    public boolean isSignedIn() {
        return token() != null;
    }

    public String fullName() {
        return prefs.getString(KEY_NAME, "");
    }

    public String email() {
        return prefs.getString(KEY_EMAIL, "");
    }

    public String phone() {
        return prefs.getString(KEY_PHONE, "");
    }

    public void saveAuth(String token, String fullName, String email, String phone) {
        prefs.edit()
                .putString(KEY_TOKEN, token)
                .putString(KEY_NAME, fullName)
                .putString(KEY_EMAIL, email)
                .putString(KEY_PHONE, phone)
                .apply();
    }

    /** Remembers a phone number the reporter typed, without signing them in. */
    public void savePhone(String phone) {
        prefs.edit().putString(KEY_PHONE, phone).apply();
    }

    public void clearAuth() {
        prefs.edit()
                .remove(KEY_TOKEN)
                .remove(KEY_NAME)
                .remove(KEY_EMAIL)
                .apply();
    }

    // ------------------------------------------------------------ endpoint

    public String baseUrl() {
        String stored = emptyToNull(prefs.getString(KEY_BASE_URL, null));
        String url = (stored == null) ? defaultBaseUrl : stored;

        while (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }

        return url;
    }

    public boolean isDefaultBaseUrl() {
        return emptyToNull(prefs.getString(KEY_BASE_URL, null)) == null;
    }

    public void setBaseUrl(String url) {
        // Strip any pasted path, e.g. https://host/portal/login -> https://host.
        String trimmed = Servers.origin(url);

        if (trimmed.isEmpty() || trimmed.equals(defaultBaseUrl)) {
            prefs.edit().remove(KEY_BASE_URL).apply();
            return;
        }

        prefs.edit().putString(KEY_BASE_URL, trimmed).apply();
    }

    public void resetBaseUrl() {
        prefs.edit().remove(KEY_BASE_URL).apply();
    }

    private static String emptyToNull(String value) {
        return (value == null || value.trim().isEmpty()) ? null : value.trim();
    }
}
