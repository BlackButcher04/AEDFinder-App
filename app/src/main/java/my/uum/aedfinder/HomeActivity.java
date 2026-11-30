package my.uum.aedfinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import org.json.JSONObject;

/**
 * Screen 1 of 4: Home / SOS.
 *
 * <p>Deliberately one large target and one secondary action. A bystander
 * under stress should not have to choose between four buttons, and everything
 * that is not "send help" or "find an AED" lives below the fold.
 */
public final class HomeActivity extends AppCompatActivity {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private AedFinderApp app;
    private Session session;

    private TextView sessionText;
    private MaterialButton signInButton;
    private TextView serverText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);

        app = AedFinderApp.get(this);
        session = app.session();

        sessionText = findViewById(R.id.homeSession);
        signInButton = findViewById(R.id.homeSignIn);
        serverText = findViewById(R.id.homeServer);

        findViewById(R.id.homeSos).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, ConfirmActivity.class));
            }
        });

        findViewById(R.id.homeNearby).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(HomeActivity.this, NearbyActivity.class));
            }
        });

        signInButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (session.isSignedIn()) {
                    confirmSignOut();
                } else {
                    showAuthDialog();
                }
            }
        });

        serverText.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showServerDialog();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSessionUi();
    }

    private void refreshSessionUi() {
        if (session.isSignedIn()) {
            String name = session.fullName();

            if (name == null || name.trim().isEmpty()) {
                name = session.email();
            }

            sessionText.setText(getString(R.string.home_signed_in, name));
            signInButton.setText(R.string.auth_sign_out);
        } else {
            sessionText.setText(R.string.home_guest);
            signInButton.setText(R.string.home_sign_in);
        }

        serverText.setText(getString(R.string.home_server, session.baseUrl()));
    }

    // ------------------------------------------------------------------ auth

    private void showAuthDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_auth, null);

        final TextInputLayout nameLayout = content.findViewById(R.id.authNameLayout);
        final TextInputLayout phoneLayout = content.findViewById(R.id.authPhoneLayout);
        final TextInputLayout emailLayout = content.findViewById(R.id.authEmailLayout);
        final TextInputLayout passwordLayout = content.findViewById(R.id.authPasswordLayout);
        final TextInputEditText nameInput = content.findViewById(R.id.authName);
        final TextInputEditText emailInput = content.findViewById(R.id.authEmail);
        final TextInputEditText phoneInput = content.findViewById(R.id.authPhone);
        final TextInputEditText passwordInput = content.findViewById(R.id.authPassword);
        final CheckBox registerBox = content.findViewById(R.id.authRegister);
        final ProgressBar progress = content.findViewById(R.id.authProgress);

        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.auth_title)
                .setView(content)
                .setPositiveButton(R.string.auth_sign_in, null)
                .setNegativeButton(R.string.auth_cancel, null)
                .create();

        dialog.show();

        registerBox.setOnCheckedChangeListener((button, checked) -> {
            int visibility = checked ? View.VISIBLE : View.GONE;
            nameLayout.setVisibility(visibility);
            phoneLayout.setVisibility(visibility);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(
                    checked ? R.string.auth_register_action : R.string.auth_sign_in
            );
        });

        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String email = textOf(emailInput);
            String password = textOf(passwordInput);
            boolean registering = registerBox.isChecked();

            emailLayout.setError(null);
            passwordLayout.setError(null);
            nameLayout.setError(null);
            phoneLayout.setError(null);

            if (email.isEmpty() || !email.contains("@")) {
                emailLayout.setError(getString(R.string.auth_email));
                return;
            }

            if (password.length() < MIN_PASSWORD_LENGTH) {
                passwordLayout.setError(getString(R.string.auth_password));
                return;
            }

            final String name = textOf(nameInput);
            final String phone = textOf(phoneInput);

            if (registering && name.length() < 2) {
                nameLayout.setError(getString(R.string.auth_full_name));
                return;
            }

            if (registering && phone.length() < 7) {
                phoneLayout.setError(getString(R.string.auth_phone));
                return;
            }

            progress.setVisibility(View.VISIBLE);
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);

            app.io().execute(() -> {
                try {
                    JSONObject root = registering
                            ? app.api().register(name, email, phone, password)
                            : app.api().login(email, password);

                    String token = root.optString("token", "");
                    JSONObject user = root.optJSONObject("user");

                    String fullName = user != null ? user.optString("full_name", name) : name;
                    String userEmail = user != null ? user.optString("email", email) : email;
                    String userPhone = user != null ? user.optString("phone_number", phone) : phone;

                    if (token.isEmpty()) {
                        throw new ApiException("BAD_RESPONSE", "The server did not return a token.", -2);
                    }

                    app.main().post(() -> {
                        session.saveAuth(token, fullName, userEmail, userPhone);
                        progress.setVisibility(View.GONE);
                        dialog.dismiss();
                        refreshSessionUi();
                        Toast.makeText(this, R.string.home_signed_in_toast, Toast.LENGTH_SHORT).show();
                    });
                } catch (ApiException e) {
                    app.main().post(() -> {
                        progress.setVisibility(View.GONE);
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                        passwordLayout.setError(e.getMessage());
                    });
                }
            });
        });
    }

    private void confirmSignOut() {
        new AlertDialog.Builder(this)
                .setMessage(R.string.auth_sign_out)
                .setPositiveButton(R.string.auth_sign_out, (dialog, which) -> {
                    app.io().execute(() -> {
                        app.api().logout();
                        app.main().post(() -> {
                            session.clearAuth();
                            refreshSessionUi();
                        });
                    });
                })
                .setNegativeButton(R.string.auth_cancel, null)
                .show();
    }

    // ---------------------------------------------------------------- server

    /**
     * The base URL is editable because the target changes between the
     * emulator, a Tailscale device and a tunnel hostname, and rebuilding the
     * APK to change an address is not a demo-friendly workflow.
     */
    private void showServerDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_server, null);
        final EditText input = content.findViewById(R.id.serverInput);
        input.setText(session.baseUrl());

        new AlertDialog.Builder(this)
                .setTitle(R.string.server_title)
                .setView(content)
                .setPositiveButton(R.string.server_save, (dialog, which) -> {
                    session.setBaseUrl(input.getText().toString());
                    refreshSessionUi();
                    // Show the normalised value so a pasted /portal/login link
                    // visibly becomes its origin rather than silently failing.
                    Toast.makeText(this, getString(R.string.home_server, session.baseUrl()),
                            Toast.LENGTH_LONG).show();
                })
                .setNeutralButton(R.string.server_reset, (dialog, which) -> {
                    session.resetBaseUrl();
                    refreshSessionUi();
                })
                .setNegativeButton(R.string.auth_cancel, null)
                .show();
    }

    private static String textOf(EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
