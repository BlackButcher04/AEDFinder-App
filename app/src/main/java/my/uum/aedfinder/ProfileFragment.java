package my.uum.aedfinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;

import my.uum.aedfinder.model.Profile;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import java.util.Locale;

/**
 * Tab 5 of 5 — Profile (Figma M-11c), with the emergency information the
 * hospital actually receives with an alert.
 *
 * <p>Read from {@code GET /api/profile}, edited on {@link ProfileEditActivity}.
 * A guest sees the sign-in offer instead of an empty form.
 */
public final class ProfileFragment extends Fragment {

    private AedFinderApp app;
    private Session session;

    private TextView avatar;
    private TextView name;
    private TextView email;
    private TextView blood;
    private TextView contact;
    private TextView notes;
    private TextView guest;
    private TextView server;
    private TextView termsState;
    private View infoCard;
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
        blood = view.findViewById(R.id.profileBloodType);
        contact = view.findViewById(R.id.profileContact);
        notes = view.findViewById(R.id.profileNotes);
        guest = view.findViewById(R.id.profileGuest);
        server = view.findViewById(R.id.profileServer);
        termsState = view.findViewById(R.id.profileTermsState);
        infoCard = view.findViewById(R.id.profileInfoCard);
        signIn = view.findViewById(R.id.profileSignIn);

        signIn.setOnClickListener(v -> {
            if (session.isSignedIn()) {
                confirmSignOut();
            } else {
                startActivity(new Intent(requireContext(), LoginActivity.class));
            }
        });

        view.findViewById(R.id.profileEdit).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ProfileEditActivity.class)));

        server.setOnClickListener(v -> showServerDialog());

        view.findViewById(R.id.profileTerms).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), TermsActivity.class)));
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

            infoCard.setVisibility(View.VISIBLE);
            guest.setVisibility(View.GONE);

            loadProfile();
        } else {
            name.setText(R.string.home_guest);
            email.setText("");
            avatar.setText("ME");
            signIn.setText(R.string.auth_sign_in);
            signIn.setTextColor(requireContext().getColor(R.color.primary_700));

            infoCard.setVisibility(View.GONE);
            guest.setVisibility(View.VISIBLE);
        }

        server.setText(getString(R.string.home_server, session.baseUrl()));

        if (my.uum.aedfinder.terms.Terms.isAccepted(requireContext())) {
            termsState.setText(getString(
                    R.string.terms_accepted,
                    my.uum.aedfinder.terms.Terms.VERSION,
                    my.uum.aedfinder.terms.Terms.acceptedAt(requireContext())
            ));
        } else {
            termsState.setText(R.string.terms_not_accepted);
        }
    }

    private void loadProfile() {
        app.io().execute(() -> {
            try {
                Profile profile = app.api().profile();

                app.main().post(() -> {
                    if (!isAdded()) {
                        return;
                    }

                    blood.setText(profile.bloodType.isEmpty()
                            ? getString(R.string.profile_not_set)
                            : profile.bloodType);
                    contact.setText(profile.emergencyContact.isEmpty()
                            ? getString(R.string.profile_not_set)
                            : profile.emergencyContact);
                    notes.setText(profile.medicalNotes.isEmpty()
                            ? getString(R.string.profile_not_set)
                            : profile.medicalNotes);
                });
            } catch (ApiException e) {
                app.main().post(() -> {
                    if (isAdded()) {
                        notes.setText(e.getMessage());
                    }
                });
            }
        });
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
}
