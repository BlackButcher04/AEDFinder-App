package my.uum.aedfinder.model;

import my.uum.aedfinder.util.JsonText;

import org.json.JSONObject;

import java.util.Locale;

/**
 * One row of {@code GET /api/alerts} — a reporter's own alert, read from
 * {@code v_alert_board}.
 *
 * <p>The view has no {@code alert_ref} column: the reference is derived from
 * the alert id and the year of the check-in, exactly as
 * {@code AlertService::create()} formats it, so the list and the confirmation
 * screen agree.
 */
public final class AlertRow {

    public final long alertId;
    public final String incidentType;
    public final String status;
    public final String checkinTime;
    public final String nearestAedName;
    public final String nearestAedFloor;
    public final String dispatchStatus;
    public final String ambulanceUnit;

    private AlertRow(
            long alertId,
            String incidentType,
            String status,
            String checkinTime,
            String nearestAedName,
            String nearestAedFloor,
            String dispatchStatus,
            String ambulanceUnit
    ) {
        this.alertId = alertId;
        this.incidentType = incidentType;
        this.status = status;
        this.checkinTime = checkinTime;
        this.nearestAedName = nearestAedName;
        this.nearestAedFloor = nearestAedFloor;
        this.dispatchStatus = dispatchStatus;
        this.ambulanceUnit = ambulanceUnit;
    }

    public static AlertRow fromJson(JSONObject json) {
        return new AlertRow(
                json.optLong("alert_id", 0L),
                JsonText.of(json, "incident_type", "UNDETERMINED"),
                JsonText.of(json, "alert_status", "PENDING"),
                JsonText.of(json, "checkin_time"),
                JsonText.of(json, "nearest_aed_name"),
                JsonText.of(json, "nearest_aed_floor"),
                JsonText.of(json, "latest_dispatch_status"),
                JsonText.of(json, "ambulance_unit")
        );
    }

    /** ALT-YYYY-NNNN, matching what the server returned when the alert was made. */
    public String reference() {
        String year;

        if (checkinTime != null && checkinTime.length() >= 4
                && Character.isDigit(checkinTime.charAt(0))) {
            year = checkinTime.substring(0, 4);
        } else {
            year = String.valueOf(java.util.Calendar.getInstance().get(java.util.Calendar.YEAR));
        }

        return String.format(Locale.UK, "ALT-%s-%04d", year, alertId);
    }

    /**
     * The server stores UTC ("2026-12-01 07:28:00"). The row shows the same
     * instant in the device's zone — a reporter reading "07:28" at half past
     * three would rightly distrust the whole screen.
     */
    public String when() {
        if (checkinTime == null || checkinTime.length() < 19) {
            return checkinTime;
        }

        try {
            java.text.SimpleDateFormat parser =
                    new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK);
            parser.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));

            java.util.Date instant = parser.parse(checkinTime);

            if (instant == null) {
                return checkinTime;
            }

            java.text.SimpleDateFormat display =
                    new java.text.SimpleDateFormat("d MMM yyyy, HH:mm", Locale.UK);

            return display.format(instant);
        } catch (java.text.ParseException e) {
            return checkinTime;
        }
    }
}
