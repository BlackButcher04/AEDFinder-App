package my.uum.aedfinder;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.model.Profile;
import my.uum.aedfinder.net.ApiException;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Edit emergency information (Figma M-13).
 *
 * <p>Reads the current profile from {@code GET /api/profile} rather than
 * trusting what the previous screen passed, so the form always starts from the
 * server's state. Saving sends the five editable fields; an empty optional
 * field is sent as JSON null, which clears it — "not set" is a legitimate
 * value, not a failure to update.
 */
public final class ProfileEditActivity extends AppCompatActivity {

    /** Index 0 is "Not set"; the rest match the server's accepted values. */
    private static final String[] BLOOD_VALUES = {
            "", "A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"
    };

    private AedFinderApp app;

    private EditText fullName;
    private EditText phone;
    private EditText contact;
    private EditText notes;
    private Spinner bloodType;
    private ProgressBar progress;
    private TextView error;

    private Profile loaded;
    private boolean saving;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile_edit);

        app = AedFinderApp.get(this);

        fullName = findViewById(R.id.editFullName);
        phone = findViewById(R.id.editPhone);
        contact = findViewById(R.id.editContact);
        notes = findViewById(R.id.editNotes);
        bloodType = findViewById(R.id.editBloodType);
        progress = findViewById(R.id.editProgress);
        error = findViewById(R.id.editError);

        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                this,
                R.array.blood_types,
                android.R.layout.simple_spinner_item
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        bloodType.setAdapter(adapter);

        findViewById(R.id.editSave).setOnClickListener(v -> save());

        load();
    }

    private void load() {
        progress.setVisibility(View.VISIBLE);
        findViewById(R.id.editSave).setEnabled(false);

        app.io().execute(() -> {
            try {
                Profile profile = app.api().profile();

                app.main().post(() -> {
                    loaded = profile;
                    progress.setVisibility(View.GONE);
                    findViewById(R.id.editSave).setEnabled(true);
                    bind(profile);
                });
            } catch (ApiException e) {
                app.main().post(() -> {
                    progress.setVisibility(View.GONE);
                    findViewById(R.id.editSave).setEnabled(true);
                    showError(e.getMessage());
                });
            }
        });
    }

    private void bind(Profile profile) {
        fullName.setText(profile.fullName);
        phone.setText(profile.phoneNumber);
        contact.setText(profile.emergencyContact);
        notes.setText(profile.medicalNotes);

        for (int i = 0; i < BLOOD_VALUES.length; i++) {
            if (BLOOD_VALUES[i].equals(profile.bloodType)) {
                bloodType.setSelection(i);

                return;
            }
        }

        bloodType.setSelection(0);
    }

    private void save() {
        if (saving) {
            return;
        }

        String name = text(fullName);
        String phoneNumber = text(phone);
        String contactNumber = text(contact);
        String medicalNotes = text(notes);

        error.setVisibility(View.GONE);

        if (name.length() < 2) {
            showError(getString(R.string.auth_full_name));

            return;
        }

        if (phoneNumber.length() < 7) {
            showError(getString(R.string.auth_phone));

            return;
        }

        if (!contactNumber.isEmpty() && contactNumber.length() < 7) {
            showError(getString(R.string.profile_contact));

            return;
        }

        JSONObject patch = new JSONObject();

        try {
            patch.put("full_name", name);
            patch.put("phone_number", phoneNumber);
            patch.put("emergency_contact", contactNumber.isEmpty() ? JSONObject.NULL : contactNumber);
            patch.put("blood_type", selectedBloodType());
            patch.put("medical_notes", medicalNotes.isEmpty() ? JSONObject.NULL : medicalNotes);
        } catch (JSONException e) {
            showError(getString(R.string.profile_not_set));

            return;
        }

        setBusy(true);

        app.io().execute(() -> {
            try {
                app.api().updateProfile(patch);

                app.main().post(() -> {
                    setBusy(false);
                    Toast.makeText(this, R.string.profile_saved, Toast.LENGTH_SHORT).show();
                    finish();
                });
            } catch (ApiException e) {
                app.main().post(() -> {
                    setBusy(false);
                    showError(e.getMessage());
                });
            }
        });
    }

    private Object selectedBloodType() {
        int index = bloodType.getSelectedItemPosition();

        if (index <= 0 || index >= BLOOD_VALUES.length) {
            return JSONObject.NULL;
        }

        return BLOOD_VALUES[index];
    }

    private void setBusy(boolean busy) {
        saving = busy;
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        findViewById(R.id.editSave).setEnabled(!busy);
    }

    private void showError(String message) {
        error.setText(message);
        error.setVisibility(View.VISIBLE);
    }

    private static String text(EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }
}
