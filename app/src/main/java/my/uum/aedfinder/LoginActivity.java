package my.uum.aedfinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import org.json.JSONObject;

/**
 * Log in (Figma M-02).
 *
 * <p>Trades email and password for a bearer token from
 * {@code POST /api/auth/login}. The token is what lets the Result screen follow
 * a dispatch, so this screen is the difference between a bystander report and
 * a report you can track.
 */
public final class LoginActivity extends AppCompatActivity {

    private AedFinderApp app;
    private Session session;

    private EditText email;
    private EditText password;
    private ProgressBar progress;
    private TextView error;
    private android.widget.CheckBox terms;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        app = AedFinderApp.get(this);
        session = app.session();

        email = findViewById(R.id.loginEmail);
        password = findViewById(R.id.loginPassword);
        progress = findViewById(R.id.loginProgress);
        error = findViewById(R.id.loginError);
        terms = findViewById(R.id.loginTermsAccept);

        terms.setChecked(my.uum.aedfinder.terms.Terms.isAccepted(this));

        findViewById(R.id.loginTermsLink).setOnClickListener(v ->
                startActivity(new Intent(this, TermsActivity.class)));

        if (!session.email().isEmpty()) {
            email.setText(session.email());
        }

        findViewById(R.id.loginSubmit).setOnClickListener(v -> submit());
        findViewById(R.id.loginRegister).setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class)));
        findViewById(R.id.loginForgot).setOnClickListener(v ->
                Toast.makeText(this, R.string.phase2_note, Toast.LENGTH_SHORT).show());
    }

    private void submit() {
        String mail = text(email);
        String pass = text(password);

        error.setVisibility(View.GONE);

        if (!terms.isChecked()) {
            showError(getString(R.string.terms_required));

            return;
        }

        if (mail.isEmpty() || !mail.contains("@")) {
            showError(getString(R.string.auth_email));

            return;
        }

        if (pass.length() < 8) {
            showError(getString(R.string.auth_password));

            return;
        }

        setBusy(true);

        app.io().execute(() -> {
            try {
                JSONObject root = app.api().login(mail, pass);
                store(root, mail);
                app.main().post(this::toMain);
            } catch (ApiException e) {
                app.main().post(() -> {
                    setBusy(false);
                    showError(e.getMessage());
                });
            }
        });
    }

    void store(JSONObject root, String fallbackEmail) throws ApiException {
        String token = root.optString("token", "");

        if (token.isEmpty()) {
            throw new ApiException("BAD_RESPONSE", "The server did not return a token.", -2);
        }

        JSONObject user = root.optJSONObject("user");

        session.saveAuth(
                token,
                user != null ? user.optString("full_name", "") : "",
                user != null ? user.optString("email", fallbackEmail) : fallbackEmail,
                user != null ? user.optString("phone_number", "") : ""
        );
    }

    void toMain() {
        // Acceptance is recorded only once the account action actually
        // succeeds; a failed sign-in is not consent.
        my.uum.aedfinder.terms.Terms.accept(this);

        getSharedPreferences(OnboardingActivity.PREFS, MODE_PRIVATE)
                .edit()
                .putBoolean(OnboardingActivity.KEY_DONE, true)
                .apply();

        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.loginSubmit).setEnabled(!busy);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
