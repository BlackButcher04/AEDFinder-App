package my.uum.aedfinder;

import android.content.Intent;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import my.uum.aedfinder.location.FixProvider;
import my.uum.aedfinder.location.ManualZone;
import my.uum.aedfinder.model.AlertResult;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;
import my.uum.aedfinder.ui.Badges;
import my.uum.aedfinder.util.PhoneNumbers;

import java.util.Locale;

/**
 * Tab 3 of 5 — Emergency, i.e. the Send alert screen (Figma M-07).
 *
 * <p>Location comes from {@link FixProvider} or a manual campus zone; the
 * manual path needs no permission and no fix, so an indoor demo cannot stall
 * here. Everything the server validates is pre-empted: (0,0) is treated as a
 * failed read, an accuracy worse than 100 m is refused before the request,
 * and retries are bounded to three attempts five seconds apart with 999
 * always one tap away.
 */
public final class EmergencyFragment extends Fragment implements FixProvider.Listener {

    private static final int MAX_ATTEMPTS = 3;
    private static final long RETRY_DELAY_MS = 5000L;
    private static final long FIX_TIMEOUT_MS = 10000L;
    private static final int MAX_ACCURACY_M = 100;

    /** Matches {@code EMERGENCY_ALERT.incident_type}; order matches incident_labels. */
    private static final String[] INCIDENT_CODES = {
            "CARDIAC_ARREST",
            "UNRESPONSIVE",
            "MEDICAL_EMERGENCY",
            "UNDETERMINED"
    };

    private final Handler handler = new Handler(Looper.getMainLooper());

    private AedFinderApp app;
    private Session session;
    private FixProvider fixes;

    private TextView typeValue;
    private TextView locationName;
    private TextView locationBadge;
    private TextView locationMeta;
    private TextView reporterName;
    private TextView reporterMeta;
    private TextView error;
    private TextInputLayout phoneLayout;
    private TextInputEditText phoneInput;
    private EditText notesInput;
    private MaterialButton trigger;
    private ProgressBar progress;

    private int typeIndex;
    private ManualZone zone;
    private Location fix;
    private boolean sending;
    private int attempt;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_emergency, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        app = AedFinderApp.get(requireContext());
        session = app.session();
        fixes = new FixProvider(requireActivity());

        typeValue = view.findViewById(R.id.emgTypeValue);
        locationName = view.findViewById(R.id.emgLocationName);
        locationBadge = view.findViewById(R.id.emgLocationBadge);
        locationMeta = view.findViewById(R.id.emgLocationMeta);
        reporterName = view.findViewById(R.id.emgReporterName);
        reporterMeta = view.findViewById(R.id.emgReporterMeta);
        error = view.findViewById(R.id.emgError);
        phoneLayout = view.findViewById(R.id.emgPhoneLayout);
        phoneInput = view.findViewById(R.id.emgPhone);
        notesInput = view.findViewById(R.id.emgNotes);
        trigger = view.findViewById(R.id.emgTrigger);
        progress = view.findViewById(R.id.emgProgress);

        view.findViewById(R.id.emgTypeRow).setOnClickListener(v -> chooseType());
        view.findViewById(R.id.emgZoneButton).setOnClickListener(v -> chooseZone());
        trigger.setOnClickListener(v -> confirmAndSend());

        view.findViewById(R.id.emgQueuedRetry).setOnClickListener(v -> {
            attempt = 0;
            view.findViewById(R.id.emgQueued).setVisibility(View.GONE);
            send();
        });
        view.findViewById(R.id.emgQueuedCall).setOnClickListener(v -> dialEmergency());

        bindType();
        bindReporter();
        bindLocation();

        if (FixProvider.hasPermission(requireContext())) {
            startFix();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        bindReporter();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacksAndMessages(null);

        if (fixes != null) {
            fixes.stop();
        }
    }

    // ------------------------------------------------------------ selectors

    private void bindType() {
        typeValue.setText(getResources().getStringArray(R.array.incident_labels)[typeIndex]);
    }

    private void chooseType() {
        String[] labels = getResources().getStringArray(R.array.incident_labels);

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.emg_type)
                .setItems(labels, (dialog, which) -> {
                    typeIndex = which;
                    bindType();
                })
                .show();
    }

    private void chooseZone() {
        final String[] labels = new String[ManualZone.CAMPUS.size()];

        for (int i = 0; i < ManualZone.CAMPUS.size(); i++) {
            labels[i] = ManualZone.CAMPUS.get(i).label();
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.emg_choose_zone)
                .setItems(labels, (dialog, which) -> {
                    zone = ManualZone.CAMPUS.get(which);
                    bindLocation();
                })
                .setNeutralButton(R.string.emg_use_gps, (dialog, which) -> {
                    zone = null;
                    startFix();
                })
                .show();
    }

    private void bindReporter() {
        if (session.isSignedIn()) {
            reporterName.setText(session.fullName().isEmpty() ? session.email() : session.fullName());
            reporterMeta.setText(session.phone());
            phoneLayout.setVisibility(View.GONE);
        } else {
            reporterName.setText(R.string.emg_guest_reporter);
            reporterMeta.setText("");
            phoneLayout.setVisibility(View.VISIBLE);

            if (phoneInput.getText() == null || phoneInput.getText().toString().isEmpty()) {
                phoneInput.setText(session.phone());
            }
        }
    }

    // -------------------------------------------------------------- location

    private void startFix() {
        if (!FixProvider.hasPermission(requireContext())) {
            if (FixProvider.isBlocked(requireActivity())) {
                FixProvider.showBlockedDialog(requireActivity());
            } else {
                fixes.requestChecked(REQ_LOCATION, () -> {
                    if (FixProvider.isBlocked(requireActivity())) {
                        FixProvider.showBlockedDialog(requireActivity());
                    }
                });
            }

            return;
        }

        locationName.setText(R.string.emg_locating);
        bindLocationBadge(R.color.line_100, R.color.ink_500, "…");
        fixes.fetch(this, FIX_TIMEOUT_MS);
    }

    private static final int REQ_LOCATION = 51;

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQ_LOCATION
                && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startFix();
        }
    }

    @Override
    public void onFix(Location location, boolean fresh) {
        fix = location;
        zone = null;
        bindLocation();
    }

    @Override
    public void onFailure(String reason) {
        fix = null;
        bindLocation();
    }

    private void bindLocation() {
        if (zone != null) {
            locationName.setText(zone.name);
            locationMeta.setText(String.format(
                    Locale.UK,
                    "Manual zone · %.4f, %.4f",
                    zone.latitude,
                    zone.longitude
            ));
            bindLocationBadge(R.color.line_100, R.color.ink_500, "MANUAL");

            return;
        }

        if (fix == null) {
            locationName.setText(R.string.emg_no_fix);
            locationMeta.setText(R.string.emg_no_fix_meta);
            bindLocationBadge(R.color.warning_tint, R.color.warning_700, "NO FIX");

            return;
        }

        locationName.setText(R.string.emg_current_position);
        locationMeta.setText(String.format(
                Locale.UK,
                "WGS84 · %.4f, %.4f · GPS on",
                fix.getLatitude(),
                fix.getLongitude()
        ));
        bindLocationBadge(
                R.color.primary_tint,
                R.color.primary_700,
                fix.hasAccuracy() ? getString(R.string.emg_fix, Math.round(fix.getAccuracy())) : "GPS ON"
        );
    }

    private void bindLocationBadge(int background, int foreground, String text) {
        Badges.applyText(locationBadge, background, foreground, text);
    }

    // ------------------------------------------------------------------ send

    private void confirmAndSend() {
        if (sending) {
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.emg_confirm_title)
                .setMessage(R.string.emg_confirm_body)
                .setNegativeButton(R.string.emg_confirm_cancel, null)
                .setPositiveButton(R.string.emg_confirm_send, (dialog, which) -> send())
                .show();
    }

    private void send() {
        if (sending) {
            return;
        }

        error.setVisibility(View.GONE);
        phoneLayout.setError(null);

        double latitude;
        double longitude;
        Integer accuracy = null;

        if (zone != null) {
            latitude = zone.latitude;
            longitude = zone.longitude;
        } else if (fix != null) {
            latitude = fix.getLatitude();
            longitude = fix.getLongitude();

            if (fix.hasAccuracy()) {
                int measured = Math.round(fix.getAccuracy());

                if (measured > MAX_ACCURACY_M) {
                    showError(getString(R.string.emg_accuracy_low, measured));

                    return;
                }

                accuracy = measured;
            }
        } else {
            showError(getString(R.string.emg_no_fix));

            return;
        }

        if (latitude == 0d && longitude == 0d) {
            showError(getString(R.string.emg_no_fix));

            return;
        }

        String phone = text(phoneInput);

        if (phone.isEmpty() && session.isSignedIn()) {
            phone = session.phone();
        }

        if (!phone.isEmpty() && !PhoneNumbers.isPlausible(phone)) {
            phoneLayout.setError(getString(R.string.auth_phone));

            return;
        }

        if (phone.isEmpty() && !session.isSignedIn()) {
            phoneLayout.setError(getString(R.string.emg_phone_required));

            return;
        }

        final double lat = latitude;
        final double lng = longitude;
        final Integer acc = accuracy;
        final String incident = INCIDENT_CODES[typeIndex];
        final String reporter = phone;
        final String notes = text(notesInput);

        setBusy(true);

        app.io().execute(() -> {
            try {
                AlertResult result = app.api().createAlert(lat, lng, acc, incident, reporter, notes);

                app.main().post(() -> onSent(result, reporter));
            } catch (ApiException e) {
                app.main().post(() -> onFailed(e));
            }
        });
    }

    private void onSent(AlertResult result, String phone) {
        setBusy(false);

        if (!phone.isEmpty()) {
            session.savePhone(phone);
        }

        Intent intent = new Intent(requireContext(), AlertSentActivity.class);
        intent.putExtra(AlertSentActivity.EXTRA_ALERT_ID, result.alertId);
        intent.putExtra(AlertSentActivity.EXTRA_ALERT_REF, result.reference);
        intent.putExtra(AlertSentActivity.EXTRA_STATUS, result.status);
        intent.putExtra(AlertSentActivity.EXTRA_INCIDENT, result.incidentType);
        intent.putExtra(AlertSentActivity.EXTRA_CAN_POLL, session.isSignedIn());

        if (result.nearest != null) {
            intent.putExtra(AlertSentActivity.EXTRA_AED_NAME, result.nearest.locationName);
            intent.putExtra(AlertSentActivity.EXTRA_AED_FLOOR, result.nearest.floor);
            intent.putExtra(AlertSentActivity.EXTRA_AED_DISTANCE_KM, result.nearest.distanceKm);
            intent.putExtra(AlertSentActivity.EXTRA_AED_STATUS, result.nearest.status);
        }

        startActivity(intent);
    }

    private void onFailed(ApiException e) {
        attempt++;

        if (e.isRetryable() && attempt < MAX_ATTEMPTS) {
            error.setText(getString(R.string.emg_sending));
            error.setVisibility(View.VISIBLE);
            progress.setVisibility(View.VISIBLE);

            handler.postDelayed(this::send, RETRY_DELAY_MS);

            return;
        }

        setBusy(false);

        // Out of retries on a network failure: show the queued state (M-15b)
        // rather than a bare error, because the alert is still unsent and the
        // next action is either retry or dial 999.
        View queued = getView() == null ? null : getView().findViewById(R.id.emgQueued);

        if (e.isNetworkFailure() && queued != null) {
            error.setVisibility(View.GONE);
            queued.setVisibility(View.VISIBLE);

            return;
        }

        showError(e.getMessage() == null ? getString(R.string.emg_failed) : e.getMessage());
    }

    private void showError(String message) {
        setBusy(false);
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private void setBusy(boolean busy) {
        sending = busy;
        trigger.setEnabled(!busy);
        trigger.setText(busy ? R.string.emg_sending : R.string.emg_trigger);
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);

        if (busy) {
            error.setVisibility(View.GONE);
        }
    }

    private static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    private void dialEmergency() {
        String number = app.config().emergencyNumber;

        if (number == null || number.trim().isEmpty()) {
            number = "999";
        }

        startActivity(new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + number)));
    }
}
