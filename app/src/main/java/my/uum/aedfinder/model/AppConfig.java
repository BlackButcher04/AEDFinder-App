package my.uum.aedfinder.model;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The public half of {@code GET /api/bootstrap}.
 *
 * <p>Only {@code is_public = 1} rows reach this route, so there is nothing
 * here that a client should not see. Note that {@code api.base_url} is
 * deliberately <em>not</em> used as this app's own origin: on the demo
 * deployment it is still the placeholder {@code https://aedfinder.example},
 * and an app that configures itself from a value that points nowhere cannot
 * recover. {@link #publicBaseUrl} is exposed for display and diagnostics
 * only.
 */
public final class AppConfig {

    private static final int DEFAULT_TIMEOUT_MS = 8000;
    private static final String DEFAULT_EMERGENCY_NUMBER = "999";
    private static final int DEFAULT_MAP_ZOOM = 16;

    public final String appName;
    public final int timeoutMs;
    public final String emergencyNumber;
    public final double defaultLat;
    public final double defaultLng;
    public final String publicBaseUrl;

    /** Raster template from {@code map.tile_url}; may be empty. */
    public final String mapTileUrl;

    /** Attribution the tile licence requires; may be empty. */
    public final String mapAttribution;

    public final int mapZoom;

    private AppConfig(
            String appName,
            int timeoutMs,
            String emergencyNumber,
            double defaultLat,
            double defaultLng,
            String publicBaseUrl,
            String mapTileUrl,
            String mapAttribution,
            int mapZoom
    ) {
        this.appName = appName;
        this.timeoutMs = timeoutMs;
        this.emergencyNumber = emergencyNumber;
        this.defaultLat = defaultLat;
        this.defaultLng = defaultLng;
        this.publicBaseUrl = publicBaseUrl;
        this.mapTileUrl = mapTileUrl;
        this.mapAttribution = mapAttribution;
        this.mapZoom = mapZoom;
    }

    /**
     * Used when {@code /api/bootstrap} is unreachable. The SOS path must not
     * depend on a configuration round trip: a bystander in an emergency gets
     * a working button even if the config cache is cold.
     */
    public static AppConfig defaults() {
        return new AppConfig(
                "AEDFinder",
                DEFAULT_TIMEOUT_MS,
                DEFAULT_EMERGENCY_NUMBER,
                6.4631d,
                100.5064d,
                "",
                "",
                "",
                DEFAULT_MAP_ZOOM
        );
    }

    public static AppConfig fromBootstrap(JSONObject root) throws JSONException {
        JSONObject config = root.optJSONObject("config");
        AppConfig fallback = defaults();

        if (config == null) {
            return fallback;
        }

        int timeout = config.optInt("api.timeout_ms", fallback.timeoutMs);

        // A zero or negative timeout would make HttpURLConnection block
        // forever, so treat it as absent.
        if (timeout <= 0) {
            timeout = fallback.timeoutMs;
        }

        int zoom = config.optInt("map.default_zoom", fallback.mapZoom);

        if (zoom < 2 || zoom > 19) {
            zoom = fallback.mapZoom;
        }

        return new AppConfig(
                config.optString("app.name", fallback.appName),
                timeout,
                nonEmpty(config.optString("notify.emergency_number", ""), fallback.emergencyNumber),
                number(config.opt("map.default_lat"), fallback.defaultLat),
                number(config.opt("map.default_lng"), fallback.defaultLng),
                config.optString("api.base_url", ""),
                config.optString("map.tile_url", ""),
                config.optString("map.attribution", ""),
                zoom
        );
    }

    private static String nonEmpty(String value, String fallback) {
        return (value == null || value.trim().isEmpty()) ? fallback : value.trim();
    }

    /**
     * JSON numbers arrive as numbers here, but the server sends coordinates
     * from PDO as strings on other routes, so accept both.
     */
    private static double number(Object value, double fallback) {
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }

        if (value instanceof String) {
            try {
                return Double.parseDouble(((String) value).trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }

        return fallback;
    }
}
