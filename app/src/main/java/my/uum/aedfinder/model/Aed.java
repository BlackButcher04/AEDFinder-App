package my.uum.aedfinder.model;

import org.json.JSONObject;

import my.uum.aedfinder.util.JsonText;

import java.util.Locale;

/**
 * One AED location, exactly as the API returns it.
 *
 * <p>Coordinates and {@code distance_km} arrive as strings because PDO hands
 * MySQL DECIMAL columns back that way, so parsing is lenient about the JSON
 * type. The distance is always the server's number: this client never
 * computes a distance of its own (BUILD_PLAN section 6, handoff section 1).
 */
public final class Aed {

    public static final String STATUS_AVAILABLE = "AVAILABLE";
    public static final String STATUS_IN_USE = "IN_USE";
    public static final String STATUS_MAINT = "MAINT";

    public final int id;
    public final String locationName;
    public final String buildingName;
    public final String floor;
    public final String status;
    public final double latitude;
    public final double longitude;
    public final double distanceKm;

    private Aed(
            int id,
            String locationName,
            String buildingName,
            String floor,
            String status,
            double latitude,
            double longitude,
            double distanceKm
    ) {
        this.id = id;
        this.locationName = locationName;
        this.buildingName = buildingName;
        this.floor = floor;
        this.status = status;
        this.latitude = latitude;
        this.longitude = longitude;
        this.distanceKm = distanceKm;
    }

    public static Aed fromJson(JSONObject json) {
        return new Aed(
                json.optInt("aed_id", 0),
                JsonText.of(json, "location_name"),
                JsonText.of(json, "building_name"),
                JsonText.of(json, "building_floor"),
                JsonText.of(json, "operational_status"),
                number(json.opt("latitude"), 0d),
                number(json.opt("longitude"), 0d),
                number(json.opt("distance_km"), -1d)
        );
    }

    /** True when the server's distance rounds to "you are standing in it". */
    public boolean isAtLocation() {
        return distanceKm >= 0d && distanceKm < 0.01d;
    }

    /** Human-readable distance for a list row. "" when the server sent none. */
    public String distanceLabel() {
        if (distanceKm < 0d) {
            return "";
        }

        if (isAtLocation()) {
            return "at this location";
        }

        return String.format(Locale.UK, "%.2f km", distanceKm);
    }

    /** Compact form for cards: "120 m" under a kilometre, "1.2 km" above. */
    public String distanceShort() {
        if (distanceKm < 0d) {
            return "";
        }

        if (isAtLocation()) {
            return "at this location";
        }

        if (distanceKm < 1d) {
            long metres = Math.round(distanceKm * 1000d / 10d) * 10L;

            return metres + " m";
        }

        return String.format(Locale.UK, "%.1f km", distanceKm);
    }

    public boolean isAvailable() {
        return STATUS_AVAILABLE.equals(status);
    }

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
