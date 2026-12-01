package my.uum.aedfinder;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.ui.Badges;
import my.uum.aedfinder.util.JsonText;

import org.json.JSONObject;

import java.util.Locale;

/**
 * "Emergency alert sent" (Figma M-09 / M-15c).
 *
 * <p>Shows the server's reference and nearest AED, then polls
 * {@code GET /api/alerts/{id}} every five seconds for the dispatch state.
 * Guests cannot poll — {@code reporter_user_id} is NULL and the read route is
 * owner-or-staff only — so the screen says so instead of showing a spinner
 * that never resolves.
 */
public final class AlertSentActivity extends AppCompatActivity {

    public static final String EXTRA_ALERT_ID = "alert_id";
    public static final String EXTRA_ALERT_REF = "alert_ref";
    public static final String EXTRA_STATUS = "status";
    public static final String EXTRA_INCIDENT = "incident_type";
    public static final String EXTRA_CAN_POLL = "can_poll";
    public static final String EXTRA_AED_NAME = "aed_name";
    public static final String EXTRA_AED_FLOOR = "aed_floor";
    public static final String EXTRA_AED_DISTANCE_KM = "aed_distance_km";
    public static final String EXTRA_AED_STATUS = "aed_status";

    private static final long POLL_INTERVAL_MS = 5000L;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView ref;
    private TextView dispatchText;
    private TextView pollNote;
    private TextView step1Label;
    private TextView step2Label;
    private View step2Dot;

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
        setContentView(R.layout.activity_alert_sent);

        ref = findViewById(R.id.sentRef);
        dispatchText = findViewById(R.id.sentDispatch);
        pollNote = findViewById(R.id.sentPollNote);
        step1Label = findViewById(R.id.sentStep1Label);
        step2Label = findViewById(R.id.sentStep2Label);
        step2Dot = findViewById(R.id.sentDot2);

        Intent intent = getIntent();
        alertId = intent.getLongExtra(EXTRA_ALERT_ID, 0L);
        canPoll = intent.getBooleanExtra(EXTRA_CAN_POLL, false);

        String reference = intent.getStringExtra(EXTRA_ALERT_REF);
        ref.setText(getString(R.string.sent_ref, reference == null ? "" : reference));

        bindNearestAed(intent);

        step1Label.setText(R.string.status_pending);
        dispatchText.setText(R.string.sent_dispatch_none);

        if (canPoll && alertId > 0L) {
            pollNote.setText(R.string.sent_polling);
            polling = true;
            handler.postDelayed(pollTask, POLL_INTERVAL_MS);
        } else {
            pollNote.setText(R.string.sent_guest_note);
        }

        findViewById(R.id.sentCall).setOnClickListener(v -> dialEmergency());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        polling = false;
        handler.removeCallbacksAndMessages(null);
    }

    // ------------------------------------------------------------------ view

    private void bindNearestAed(Intent intent) {
        TextView name = findViewById(R.id.sentAedName);
        TextView floor = findViewById(R.id.sentAedFloor);
        TextView distance = findViewById(R.id.sentDistance);
        TextView empty = findViewById(R.id.sentAedEmpty);
        View card = findViewById(R.id.sentAedCard);

        String aedName = intent.getStringExtra(EXTRA_AED_NAME);
        String aedFloor = intent.getStringExtra(EXTRA_AED_FLOOR);
        String aedStatus = intent.getStringExtra(EXTRA_AED_STATUS);
        double distanceKm = intent.getDoubleExtra(EXTRA_AED_DISTANCE_KM, -1d);

        if (aedName == null || aedName.isEmpty()) {
            card.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);

            return;
        }

        card.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);

        name.setText(aedName);
        floor.setText(aedFloor == null ? "" : aedFloor);
        Badges.apply(findViewById(R.id.sentBadge), aedStatus);

        if (distanceKm < 0d) {
            distance.setVisibility(View.GONE);
        } else if (distanceKm < 0.01d) {
            distance.setText(R.string.sent_here);
        } else {
            distance.setText(String.format(Locale.UK, "%.1f km", distanceKm));
        }
    }

    // --------------------------------------------------------------- polling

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
                    if (e.httpStatus() == 401 || e.httpStatus() == 403 || e.httpStatus() == 404) {
                        polling = false;
                        pollNote.setText(R.string.sent_not_found);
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
        String unit = JsonText.of(alert, "ambulance_unit");
        String dispatch = JsonText.of(alert, "latest_dispatch_status");

        step1Label.setText(status);

        if (dispatch.isEmpty()) {
            step2Label.setText(R.string.sent_dispatch_none);
        } else {
            step2Label.setText(unit.isEmpty() ? dispatch : getString(R.string.sent_dispatch, unit));
            step2Dot.setBackgroundTintList(ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.success_700)));
        }

        if (unit.isEmpty()) {
            dispatchText.setText(R.string.sent_dispatch_none);
        } else {
            dispatchText.setText(getString(R.string.sent_dispatch, unit));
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
