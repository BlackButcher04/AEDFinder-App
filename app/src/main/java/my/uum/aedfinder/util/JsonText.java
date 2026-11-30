package my.uum.aedfinder.util;

import org.json.JSONObject;

/**
 * Null-safe string reads from the API's JSON.
 *
 * <p>{@code org.json} has a trap: for {@code {"ambulance_unit": null}},
 * {@code optString("ambulance_unit", "")} returns the four-character string
 * {@code "null"}, not the fallback. That produces text like
 * "Ambulance: null" on screen — which looks like a client bug to anyone
 * reading the demo, and did exactly that during verification.
 *
 * <p>Every optional text field from {@code v_alert_board} can be null
 * (no dispatch yet, no building floor, no ambulance unit), so those reads go
 * through here.
 */
public final class JsonText {

    private JsonText() {
        // Utility class.
    }

    public static String of(JSONObject json, String key) {
        return of(json, key, "");
    }

    public static String of(JSONObject json, String key, String fallback) {
        if (json == null || json.isNull(key)) {
            return fallback;
        }

        String value = json.optString(key, fallback);

        if (value == null || "null".equals(value)) {
            return fallback;
        }

        return value;
    }
}
