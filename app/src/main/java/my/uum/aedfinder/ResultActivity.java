package my.uum.aedfinder;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.util.JsonText;

import org.json.JSONObject;

/**
 * Screen 3 of 4: Result.
 *
 * <p>Shows the alert reference, the assigned AED and — when the report was
 * made by a signed-in user — the dispatch status, polled from
 * {@code GET /api/alerts/{id}} every five seconds.
 *
 * <p>Guest reports cannot be followed live: {@code EMERGENCY_ALERT.reporter_user_id}
 * is NULL, and the read route only allows the owner or staff. Rather than
 * show a broken poller, the screen says so and points at the phone number.
 */
public final class ResultActivity extends AppCompatActivity {

    public static final String EXTRA_ALERT_ID = "alert_id";
    public static final String EXTRA_ALERT_REF = "alert_ref";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_INCIDENT = "incident_type";
    public static final String EXTRA_CAN_POLL = "can_poll";
    public static final String EXTRA_AED_NAME = "aed_name";
    public static final String EXTRA_AED_FLOOR = "aed_floor";
    public static final String EXTRA_AED_DISTANCE_KM = "aed_distance_km";

    private static final long POLL_INTERVAL_MS = 5000L;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView statusText;
    private TextView dispatchText;
    private TextView pollNote;

    private long alertId;
    private boolean canPoll;
    private boolean polling;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            poll();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        statusText = findViewById(R.id.resultStatus);
        dispatchText = findViewById(R.id.resultDispatch);
        pollNote = findViewById(R.id.resultPollNote);

        Intent intent = getIntent();
        alertId = intent.getLongExtra(EXTRA_ALERT_ID, 0L);
        canPoll = intent.getBooleanExtra(EXTRA_CAN_POLL, false);

        String reference = intent.getStringExtra(EXTRA_ALERT_REF);
        String status = intent.getStringExtra(EXTRA_STATUS);
        String incident = intent.getStringExtra(EXTRA_INCIDENT);

        ((TextView) findViewById(R.id.resultRef)).setText(reference == null ? "" : reference);
        statusText.setText(getString(R.string.result_status, status == null ? "PENDING" : status));
        findViewById(R.id.resultIncident).setVisibility(incident == null ? View.GONE : View.VISIBLE);

        if (incident != null) {
            ((TextView) findViewById(R.id.resultIncident))
                    .setText(getString(R.string.result_incident, incident.replace('_', ' ')));
        }

        bindNearestAed(intent);

        findViewById(R.id.resultCall).setOnClickListener(v -> dialEmergency());
        findViewById(R.id.resultRefresh).setOnClickListener(this::manualRefresh);
        findViewById(R.id.resultNearby).setOnClickListener(v ->
                startActivity(new Intent(this, NearbyActivity.class)));

        if (canPoll && alertId > 0L) {
            pollNote.setText(R.string.result_polling);
            polling = true;
            handler.postDelayed(pollTask, POLL_INTERVAL_MS);
        } else {
            pollNote.setText(R.string.result_guest_note);
        }

        dispatchText.setText(R.string.result_dispatch_none);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        polling = false;
        handler.removeCallbacksAndMessages(null);
    }

    // ----------------------------------------------------------------- render

    private void bindNearestAed(Intent intent) {
        TextView name = findViewById(R.id.resultAed);
        TextView floor = findViewById(R.id.resultAedFloor);
        TextView distance = findViewById(R.id.resultAedDistance);

        String aedName = intent.getStringExtra(EXTRA_AED_NAME);
        String aedFloor = intent.getStringExtra(EXTRA_AED_FLOOR);
        double distanceKm = intent.getDoubleExtra(EXTRA_AED_DISTANCE_KM, -1d);

        if (aedName == null || aedName.isEmpty()) {
            name.setText(R.string.result_aed_none);
            floor.setVisibility(View.GONE);
            distance.setVisibility(View.GONE);
            return;
        }

        name.setText(aedName);
        floor.setText(aedFloor == null ? "" : aedFloor);

        // Phrasing belongs to the screen, not the model: "at this location"
        // must not become "at this location away".
        if (distanceKm < 0d) {
            distance.setVisibility(View.GONE);
        } else if (distanceKm < 0.01d) {
            distance.setText(R.string.result_aed_here);
        } else {
            distance.setText(getString(
                    R.string.result_aed_distance,
                    String.format(java.util.Locale.UK, "%.2f km", distanceKm)
            ));
        }
    }

    // --------------------------------------------------------------- polling

    private void manualRefresh(View ignored) {
        if (!canPoll || alertId <= 0L) {
            pollNote.setText(R.string.result_guest_note);
            return;
        }

        poll();
    }

    private void poll() {
        if (!polling) {
            return;
        }

        AedFinderApp.get(this).io().execute(() -> {
            try {
                JSONObject root = AedFinderApp.get(this).api().alert(alertId);
                JSONObject alert = root.optJSONObject("alert");

                handler.post(() -> applyAlert(alert));
            } catch (ApiException e) {
                handler.post(() -> {
                    if (e.httpStatus() == 403 || e.httpStatus() == 404 || e.httpStatus() == 401) {
                        polling = false;
                        pollNote.setText(R.string.result_not_found);
                    }
                });
            }
        });
    }

    private void applyAlert(JSONObject alert) {
        if (alert == null || isFinishing()) {
            return;
        }

        String status = JsonText.of(alert, "alert_status", "PENDING");
        statusText.setText(getString(R.string.result_status, status));

        // Both of these are null until somebody actually dispatches a unit,
        // and org.json turns JSON null into the string "null".
        String unit = JsonText.of(alert, "ambulance_unit");
        String dispatch = JsonText.of(alert, "latest_dispatch_status");

        if (unit.isEmpty() && dispatch.isEmpty()) {
            dispatchText.setText(R.string.result_dispatch_none);
        } else if (unit.isEmpty()) {
            dispatchText.setText(dispatch);
        } else {
            dispatchText.setText(getString(R.string.result_dispatch, unit));
        }

        if (polling) {
            handler.postDelayed(pollTask, POLL_INTERVAL_MS);
        }
    }

    private void dialEmergency() {
        String number = AedFinderApp.get(this).config().emergencyNumber;

        if (number == null || number.trim().isEmpty()) {
            number = "999";
        }

        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
    }
}
