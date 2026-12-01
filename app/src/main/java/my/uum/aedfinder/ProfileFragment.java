package my.uum.aedfinder;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Tab 5 of 5 — Profile (Figma M-11c / M-13).
 *
 * <p>The designed profile reads emergency information from
 * {@code PUBLIC_USER} (blood type, emergency contact, medical notes). Those
 * columns exist, but the API has no read or update route for them, so the
 * body is stated rather than faked.
 *
 * <p>Until the designed Log in / Register screens land, this tab also carries
 * the working sign-in dialog and the server address, because losing them
 * would break the dispatch-tracking demo that already works.
 */
public final class ProfileFragment extends Fragment {

    private static final int MIN_PASSWORD_LENGTH = 8;

    private AedFinderApp app;
    private Session session;

    private TextView avatar;
    private TextView name;
    private TextView email;
    private TextView server;
    private MaterialButton signIn;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_profile, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        app = AedFinderApp.get(requireContext());
        session = app.session();

        avatar = view.findViewById(R.id.profileAvatar);
        name = view.findViewById(R.id.profileName);
        email = view.findViewById(R.id.profileEmail);
        server = view.findViewById(R.id.profileServer);
        signIn = view.findViewById(R.id.profileSignIn);

        signIn.setOnClickListener(v -> {
            if (session.isSignedIn()) {
                confirmSignOut();
            } else {
                showAuthDialog();
            }
        });

        server.setOnClickListener(v -> showServerDialog());
    }

    @Override
    public void onResume() {
        super.onResume();
        bind();
    }

    private void bind() {
        if (session.isSignedIn()) {
            String full = session.fullName();
            name.setText(full.isEmpty() ? session.email() : full);
            email.setText(session.email());
            avatar.setText(initials(full));
            signIn.setText(R.string.auth_sign_out);
            signIn.setTextColor(requireContext().getColor(R.color.danger_700));
        } else {
            name.setText(R.string.home_guest);
            email.setText("");
            avatar.setText("ME");
            signIn.setText(R.string.auth_sign_in);
        }

        server.setText(getString(R.string.home_server, session.baseUrl()));
    }

    private static String initials(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "ME";
        }

        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].substring(0, 1);

        if (parts.length == 1) {
            return first.toUpperCase(Locale.UK);
        }

        return (first + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.UK);
    }

    // ------------------------------------------------------------------ auth

    private void confirmSignOut() {
        new AlertDialog.Builder(requireContext())
                .setMessage(R.string.auth_sign_out)
                .setPositiveButton(R.string.auth_sign_out, (dialog, which) -> app.io().execute(() -> {
                    app.api().logout();
                    app.main().post(() -> {
                        session.clearAuth();
                        bind();
                    });
                }))
                .setNegativeButton(R.string.auth_cancel, null)
                .show();
    }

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
        final android.widget.CheckBox registerBox = content.findViewById(R.id.authRegister);
        final ProgressBar progress = content.findViewById(R.id.authProgress);

        final AlertDialog dialog = new AlertDialog.Builder(requireContext())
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
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setText(checked ? R.string.auth_register_action : R.string.auth_sign_in);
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

            final String fullName = textOf(nameInput);
            final String phone = textOf(phoneInput);

            if (registering && fullName.length() < 2) {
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
                            ? app.api().register(fullName, email, phone, password)
                            : app.api().login(email, password);

                    String token = root.optString("token", "");
                    JSONObject user = root.optJSONObject("user");

                    String userName = user != null ? user.optString("full_name", fullName) : fullName;
                    String userEmail = user != null ? user.optString("email", email) : email;
                    String userPhone = user != null ? user.optString("phone_number", phone) : phone;

                    if (token.isEmpty()) {
                        throw new ApiException("BAD_RESPONSE", "The server did not return a token.", -2);
                    }

                    app.main().post(() -> {
                        session.saveAuth(token, userName, userEmail, userPhone);
                        progress.setVisibility(View.GONE);
                        dialog.dismiss();
                        bind();
                        Toast.makeText(requireContext(), R.string.auth_signed_in, Toast.LENGTH_SHORT).show();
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

    // ---------------------------------------------------------------- server

    private void showServerDialog() {
        View content = getLayoutInflater().inflate(R.layout.dialog_server, null);
        final EditText input = content.findViewById(R.id.serverInput);
        input.setText(session.baseUrl());

        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.server_title)
                .setView(content)
                .setPositiveButton(R.string.server_save, (dialog, which) -> {
                    session.setBaseUrl(input.getText().toString());
                    bind();
                    Toast.makeText(
                            requireContext(),
                            getString(R.string.home_server, session.baseUrl()),
                            Toast.LENGTH_LONG
                    ).show();
                })
                .setNeutralButton(R.string.server_reset, (dialog, which) -> {
                    session.resetBaseUrl();
                    bind();
                })
                .setNegativeButton(R.string.auth_cancel, null)
                .show();
    }

    private static String textOf(EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
