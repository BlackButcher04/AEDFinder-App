package my.uum.aedfinder;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.model.Aed;
import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import java.util.List;

/**
 * Welcome (Figma M-01) — the app's entry point.
 *
 * <p>Returning users skip it: once the flag is set, or the session has a token,
 * this activity forwards straight to {@link MainActivity}. The chip count is
 * real: it comes from {@code GET /api/aed/nearest} rather than being a
 * placeholder number.
 */
public final class OnboardingActivity extends AppCompatActivity {

    public static final String PREFS = "aedfinder_onboarding";
    public static final String KEY_DONE = "done";
    private static final String KEY_LOCATION_ASKED = "location_asked";
    private static final int REQ_LOCATION = 71;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AedFinderApp app = AedFinderApp.get(this);
        Session session = app.session();
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        if (session.isSignedIn() || prefs.getBoolean(KEY_DONE, false)) {
            goToMain();

            return;
        }

        setContentView(R.layout.activity_onboarding);

        final TextView available = findViewById(R.id.welcomeAvailable);

        findViewById(R.id.welcomePrimary).setOnClickListener(v -> {
            // Completing or abandoning sign-in still counts as "seen": the
            // welcome screen is not a gate.
            prefs.edit().putBoolean(KEY_DONE, true).apply();
            startActivity(new Intent(this, LoginActivity.class));
            finish();
        });

        findViewById(R.id.welcomeSecondary).setOnClickListener(v -> {
            prefs.edit().putBoolean(KEY_DONE, true).apply();
            goToMain();
        });

        AppConfig config = app.config();
        final double lat = config.defaultLat;
        final double lng = config.defaultLng;

        // First install: explain why the app wants location before the system
        // prompt appears. Asking cold gets a reflexive deny, and a deny here
        // means the AED list cannot be sorted by distance.
        if (!prefs.getBoolean(KEY_LOCATION_ASKED, false)) {
            prefs.edit().putBoolean(KEY_LOCATION_ASKED, true).apply();

            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle(R.string.loc_rationale_title)
                    .setMessage(R.string.loc_rationale_body)
                    .setPositiveButton(R.string.loc_rationale_allow, (dialog, which) ->
                            new my.uum.aedfinder.location.FixProvider(this)
                                    .requestPermission(REQ_LOCATION))
                    .setNegativeButton(R.string.loc_rationale_later, null)
                    .show();
        }

        app.io().execute(() -> {
            try {
                List<Aed> nearest = app.api().nearest(lat, lng, 5);
                int count = 0;

                for (Aed aed : nearest) {
                    if (aed.isAvailable()) {
                        count++;
                    }
                }

                final int availableCount = count;
                app.main().post(() -> available.setText(
                        getString(R.string.welcome_chip_available, availableCount)
                ));
            } catch (ApiException e) {
                app.main().post(() -> available.setVisibility(View.GONE));
            }
        });
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
