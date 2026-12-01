package my.uum.aedfinder;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import org.json.JSONObject;

/**
 * Register (Figma M-03).
 *
 * <p>{@code POST /api/auth/register} returns a token immediately, so there is
 * no second round trip before the first SOS.
 *
 * <p>The design also shows blood type on this screen. The API does not accept
 * it at registration — {@code PUBLIC_USER.blood_type} exists but has no write
 * route yet — so the field is omitted and the screen says so rather than
 * pretending a value was stored.
 */
public final class RegisterActivity extends AppCompatActivity {

    private AedFinderApp app;
    private Session session;

    private EditText name;
    private EditText email;
    private EditText phone;
    private EditText password;
    private EditText contact;
    private ProgressBar progress;
    private TextView error;
    private android.widget.CheckBox terms;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        app = AedFinderApp.get(this);
        session = app.session();

        name = findViewById(R.id.regName);
        email = findViewById(R.id.regEmail);
        phone = findViewById(R.id.regPhone);
        password = findViewById(R.id.regPassword);
        contact = findViewById(R.id.regContact);
        progress = findViewById(R.id.regProgress);
        error = findViewById(R.id.regError);
        terms = findViewById(R.id.regTermsAccept);

        terms.setChecked(my.uum.aedfinder.terms.Terms.isAccepted(this));

        findViewById(R.id.regTermsLink).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, TermsActivity.class)));

        findViewById(R.id.regSubmit).setOnClickListener(v -> submit());
    }

    private void submit() {
        String fullName = LoginActivity.text(name);
        String mail = LoginActivity.text(email);
        String phoneNumber = LoginActivity.text(phone);
        String pass = LoginActivity.text(password);
        String emergencyContact = LoginActivity.text(contact);

        error.setVisibility(View.GONE);

        if (!terms.isChecked()) {
            showError(getString(R.string.terms_required));

            return;
        }

        if (fullName.length() < 2) {
            showError(getString(R.string.auth_full_name));

            return;
        }

        if (mail.isEmpty() || !mail.contains("@")) {
            showError(getString(R.string.auth_email));

            return;
        }

        if (phoneNumber.length() < 7) {
            showError(getString(R.string.auth_phone));

            return;
        }

        if (pass.length() < 8) {
            showError(getString(R.string.auth_password));

            return;
        }

        setBusy(true);

        app.io().execute(() -> {
            try {
                JSONObject root = app.api().register(
                        fullName,
                        mail,
                        phoneNumber,
                        pass,
                        emergencyContact
                );

                String token = root.optString("token", "");

                if (token.isEmpty()) {
                    throw new ApiException("BAD_RESPONSE", "The server did not return a token.", -2);
                }

                JSONObject user = root.optJSONObject("user");

                session.saveAuth(
                        token,
                        user != null ? user.optString("full_name", fullName) : fullName,
                        user != null ? user.optString("email", mail) : mail,
                        user != null ? user.optString("phone_number", phoneNumber) : phoneNumber
                );

                app.main().post(this::toMain);
            } catch (ApiException e) {
                app.main().post(() -> {
                    setBusy(false);
                    showError(e.getMessage());
                });
            }
        });
    }

    private void toMain() {
        my.uum.aedfinder.terms.Terms.accept(this);

        getSharedPreferences(OnboardingActivity.PREFS, MODE_PRIVATE)
                .edit()
                .putBoolean(OnboardingActivity.KEY_DONE, true)
                .apply();

        android.content.Intent intent = new android.content.Intent(this, MainActivity.class);
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK
                | android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

    private void setBusy(boolean busy) {
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.regSubmit).setEnabled(!busy);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }
}
