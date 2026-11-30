package my.uum.aedfinder;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import my.uum.aedfinder.location.FixProvider;
import my.uum.aedfinder.location.ManualZone;
import my.uum.aedfinder.model.AlertResult;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;
import my.uum.aedfinder.util.PhoneNumbers;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen 2 of 4: Confirm.
 *
 * <p>This is where the demo is won or lost. Two ways to supply a location:
 * a {@link FixProvider} fix, or a manual campus zone. The zone path needs no
 * permission, no GPS and no network fix, so an indoor tutorial room cannot
 * stop the flow (BUILD_PLAN section 6, flow A1).
 *
 * <p>Retries are bounded and visible: three attempts, five seconds apart,
 * then an explicit "Call 999" and "Retry". Nothing is queued to disk — a
 * stale SOS that fires an hour later is worse than no SOS at all.
 */
public final class ConfirmActivity extends AppCompatActivity implements FixProvider.Listener {

    private static final int REQ_LOCATION = 41;
    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MS = 5000L;
    private static final long FIX_TIMEOUT_MS = 10000L;

    /** Matches {@code EMERGENCY_ALERT.incident_type}; order matches the labels array. */
    private static final String[] INCIDENT_CODES = {
            "CARDIAC_ARREST",
            "UNRESPONSIVE",
            "MEDICAL_EMERGENCY",
            "UNDETERMINED"
    };

    /** {@code api.min_accuracy_m} on the demo server. Pre-empting 422s beats explaining them. */
    private static final int MAX_ACCURACY_M = 100;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private Session session;
    private FixProvider fixes;

    private Spinner incidentSpinner;
    private Spinner zoneSpinner;
    private TextInputEditText phoneInput;
    private TextInputLayout phoneLayout;
    private TextView locationText;
    private TextView errorText;
    private MaterialButton sendButton;
    private MaterialButton callButton;
    private MaterialButton retryButton;
    private View progress;

    private Location fix;
    private boolean fixFresh;
    private ManualZone selectedZone;
    private int attempt;
    private boolean sending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_confirm);

        AedFinderApp app = AedFinderApp.get(this);
        session = app.session();
        fixes = new FixProvider(this);

        incidentSpinner = findViewById(R.id.confirmIncident);
        zoneSpinner = findViewById(R.id.confirmZone);
        phoneInput = findViewById(R.id.confirmPhone);
        phoneLayout = findViewById(R.id.confirmPhoneLayout);
        locationText = findViewById(R.id.confirmLocation);
        errorText = findViewById(R.id.confirmError);
        sendButton = findViewById(R.id.confirmSend);
        callButton = findViewById(R.id.confirmCall);
        retryButton = findViewById(R.id.confirmRetry);
        progress = findViewById(R.id.confirmProgress);

        bindIncidentTypes();
        bindZones();

        phoneInput.setText(session.phone());

        sendButton.setOnClickListener(v -> send());
        findViewById(R.id.confirmCancel).setOnClickListener(v -> finish());
        findViewById(R.id.confirmUseGps).setOnClickListener(v -> startFix());
        callButton.setOnClickListener(v -> dialEmergency());
        retryButton.setOnClickListener(v -> {
            attempt = 0;
            errorText.setVisibility(View.GONE);
            callButton.setVisibility(View.GONE);
            retryButton.setVisibility(View.GONE);
            send();
        });

        // Only start automatically when permission already exists. Otherwise
        // the system dialog would appear before the user has asked for
        // anything, and the zone fallback is right there.
        if (FixProvider.hasPermission(this)) {
            startFix();
        } else {
            locationText.setText(R.string.confirm_permission_needed);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        fixes.stop();
    }

    // ---------------------------------------------------------------- inputs

    private void bindIncidentTypes() {
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                R.array.incident_labels,
                android.R.layout.simple_spinner_item
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        incidentSpinner.setAdapter(adapter);
    }

    private void bindZones() {
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.confirm_zone_placeholder));

        for (ManualZone zone : ManualZone.CAMPUS) {
            labels.add(zone.label());
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                labels
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        zoneSpinner.setAdapter(adapter);

        zoneSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position <= 0) {
                    selectedZone = null;
                    showFixState();
                    return;
                }

                selectedZone = ManualZone.CAMPUS.get(position - 1);
                locationText.setText(getString(R.string.confirm_zone_selected, selectedZone.name));
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                // Keep the current selection.
            }
        });
    }

    // -------------------------------------------------------------- location

    private void startFix() {
        if (!FixProvider.hasPermission(this)) {
            fixes.requestPermission(REQ_LOCATION);
            return;
        }

        locationText.setText(R.string.confirm_locating);
        fix = null;
        fixFresh = false;
        fixes.fetch(this, FIX_TIMEOUT_MS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode != REQ_LOCATION) {
            return;
        }

        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;

        if (granted) {
            startFix();
        } else {
            locationText.setText(R.string.confirm_permission_needed);
        }
    }

    @Override
    public void onFix(Location location, boolean fresh) {
        this.fix = location;
        this.fixFresh = fresh;

        // A manual zone is an explicit human statement; it outranks a fix.
        if (selectedZone == null) {
            showFixState();
        }
    }

    @Override
    public void onFailure(String reason) {
        if (selectedZone != null) {
            return;
        }

        locationText.setText(
                FixProvider.REASON_PERMISSION.equals(reason)
                        ? R.string.confirm_permission_needed
                        : R.string.confirm_no_location
        );
    }

    private void showFixState() {
        if (selectedZone != null) {
            locationText.setText(getString(R.string.confirm_zone_selected, selectedZone.name));
            return;
        }

        if (fix == null) {
            locationText.setText(R.string.confirm_no_location);
            return;
        }

        if (fix.hasAccuracy()) {
            int accuracy = Math.round(fix.getAccuracy());
            locationText.setText(getString(
                    fixFresh ? R.string.confirm_accuracy : R.string.confirm_accuracy_stale,
                    accuracy
            ));
        } else {
            locationText.setText(R.string.confirm_locating);
        }
    }

    // ------------------------------------------------------------------ send

    private void send() {
        if (sending) {
            return;
        }

        errorText.setVisibility(View.GONE);
        phoneLayout.setError(null);

        double latitude;
        double longitude;
        Integer accuracy = null;

        if (selectedZone != null) {
            latitude = selectedZone.latitude;
            longitude = selectedZone.longitude;
        } else if (fix != null) {
            latitude = fix.getLatitude();
            longitude = fix.getLongitude();

            if (fix.hasAccuracy()) {
                int measured = Math.round(fix.getAccuracy());

                if (measured > MAX_ACCURACY_M) {
                    showFatal(getString(R.string.confirm_accuracy_too_low, measured));
                    return;
                }

                accuracy = measured;
            }
        } else {
            showFatal(getString(R.string.confirm_no_location));
            return;
        }

        // (0,0) is a failed sensor read. The server rejects it too, but the
        // message is clearer if it is caught here.
        if (latitude == 0d && longitude == 0d) {
            showFatal(getString(R.string.confirm_no_location));
            return;
        }

        String phone = textOf(phoneInput);

        if (phone.isEmpty() && session.isSignedIn()) {
            phone = session.phone();
        }

        if (!phone.isEmpty() && !PhoneNumbers.isPlausible(phone)) {
            phoneLayout.setError(getString(R.string.confirm_phone_invalid));
            return;
        }

        if (phone.isEmpty() && !session.isSignedIn()) {
            phoneLayout.setError(getString(R.string.confirm_phone));
            return;
        }

        final double lat = latitude;
        final double lng = longitude;
        final Integer acc = accuracy;
        final String incident = INCIDENT_CODES[incidentSpinner.getSelectedItemPosition()];
        final String reporter = phone;

        setBusy(true);

        AedFinderApp.get(this).io().execute(() -> {
            try {
                AlertResult result = AedFinderApp.get(this).api()
                        .createAlert(lat, lng, acc, incident, reporter);
                handler.post(() -> onSent(result, reporter));
            } catch (ApiException e) {
                handler.post(() -> onSendFailed(e));
            }
        });
    }

    private void onSent(AlertResult result, String phone) {
        setBusy(false);

        if (!phone.isEmpty()) {
            session.savePhone(phone);
        }

        Intent intent = new Intent(this, ResultActivity.class);
        intent.putExtra(ResultActivity.EXTRA_ALERT_ID, result.alertId);
        intent.putExtra(ResultActivity.EXTRA_ALERT_REF, result.reference);
        intent.putExtra(ResultActivity.EXTRA_STATUS, result.status);
        intent.putExtra(ResultActivity.EXTRA_INCIDENT, result.incidentType);
        intent.putExtra(ResultActivity.EXTRA_CAN_POLL, session.isSignedIn());

        if (result.nearest != null) {
            intent.putExtra(ResultActivity.EXTRA_AED_NAME, result.nearest.locationName);
            intent.putExtra(ResultActivity.EXTRA_AED_FLOOR, result.nearest.floor);
            intent.putExtra(ResultActivity.EXTRA_AED_DISTANCE_KM, result.nearest.distanceKm);
        }

        startActivity(intent);

        // Leave Home as the only screen behind Result.
        finish();
    }

    private void onSendFailed(ApiException error) {
        attempt++;

        if (error.isRetryable() && attempt < MAX_ATTEMPTS) {
            // Keep the button disabled, show progress in words.
            errorText.setText(getString(R.string.confirm_retrying, attempt + 1, MAX_ATTEMPTS));
            errorText.setVisibility(View.VISIBLE);
            progress.setVisibility(View.VISIBLE);

            handler.postDelayed(this::send, RETRY_DELAY_MS);
            return;
        }

        setBusy(false);
        showFatal(messageFor(error));
    }

    /**
     * Server codes are a contract; the messages behind them are already
     * written for a human. A few get a local rewrite because "RATE_LIMITED"
     * from an AED app must point at 999.
     */
    private String messageFor(ApiException error) {
        switch (error.code()) {
            case "RATE_LIMITED":
                return getString(R.string.confirm_rate_limited);
            case "ACCURACY_TOO_LOW":
                return getString(R.string.confirm_accuracy_server);
            case "REPORTER_REQUIRED":
                return getString(R.string.confirm_phone);
            default:
                return error.getMessage() == null ? getString(R.string.confirm_failed) : error.getMessage();
        }
    }

    private void showFatal(String message) {
        setBusy(false);
        errorText.setText(message);
        errorText.setVisibility(View.VISIBLE);
        callButton.setVisibility(View.VISIBLE);
        retryButton.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean busy) {
        sending = busy;
        sendButton.setEnabled(!busy);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);

        if (busy) {
            errorText.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------------ misc

    private void dialEmergency() {
        String number = AedFinderApp.get(this).config().emergencyNumber;

        if (number == null || number.trim().isEmpty()) {
            number = "999";
        }

        // ACTION_DIAL, not ACTION_CALL: no CALL_PHONE permission, and the
        // user sees the number before it is placed.
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
    }

    private static String textOf(android.widget.EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    @Override
    public void onBackPressed() {
        if (sending) {
            return;
        }

        super.onBackPressed();
    }
}
