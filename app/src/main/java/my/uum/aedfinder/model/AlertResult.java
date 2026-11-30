package my.uum.aedfinder.model;

import org.json.JSONArray;
import org.json.JSONObject;

import my.uum.aedfinder.util.JsonText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The response to {@code POST /api/alerts}.
 *
 * <p>{@link #nearest} may be null. That is a valid outcome, not a failure:
 * the alert is already committed server-side and the AED lookup is
 * best-effort (BR-03, AlertService section 2), so the Result screen must be
 * able to say "no AED on record" without implying the report was lost.
 */
public final class AlertResult {

    public final long alertId;
    public final String reference;
    public final String status;
    public final String incidentType;
    public final String checkinTime;
    public final Aed nearest;
    public final boolean lookupPerformed;
    public final List<Aed> candidates;

    private AlertResult(
            long alertId,
            String reference,
            String status,
            String incidentType,
            String checkinTime,
            Aed nearest,
            boolean lookupPerformed,
            List<Aed> candidates
    ) {
        this.alertId = alertId;
        this.reference = reference;
        this.status = status;
        this.incidentType = incidentType;
        this.checkinTime = checkinTime;
        this.nearest = nearest;
        this.lookupPerformed = lookupPerformed;
        this.candidates = candidates;
    }

    public static AlertResult fromJson(JSONObject json) {
        JSONObject nearestJson = json.optJSONObject("nearest_aed");
        Aed nearest = nearestJson == null ? null : Aed.fromJson(nearestJson);

        List<Aed> candidates = new ArrayList<>();
        JSONArray array = json.optJSONArray("nearest_aed_candidates");

        if (array != null) {
            for (int i = 0; i < array.length(); i++) {
                JSONObject entry = array.optJSONObject(i);

                if (entry != null) {
                    candidates.add(Aed.fromJson(entry));
                }
            }
        }

        return new AlertResult(
                json.optLong("alert_id", 0L),
                JsonText.of(json, "alert_ref"),
                JsonText.of(json, "status", "PENDING"),
                JsonText.of(json, "incident_type"),
                JsonText.of(json, "checkin_time"),
                nearest,
                json.optBoolean("aed_lookup_performed", nearest != null),
                Collections.unmodifiableList(candidates)
        );
    }
}
