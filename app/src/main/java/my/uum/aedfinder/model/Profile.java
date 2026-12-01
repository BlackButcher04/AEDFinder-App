package my.uum.aedfinder.model;

import my.uum.aedfinder.util.JsonText;

import org.json.JSONObject;

/** The signed-in user's account and emergency information. */
public final class Profile {

    public final int userId;
    public final String fullName;
    public final String email;
    public final String phoneNumber;
    public final String role;

    public final String emergencyContact;
    public final String bloodType;
    public final String medicalNotes;

    private Profile(
            int userId,
            String fullName,
            String email,
            String phoneNumber,
            String role,
            String emergencyContact,
            String bloodType,
            String medicalNotes
    ) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.role = role;
        this.emergencyContact = emergencyContact;
        this.bloodType = bloodType;
        this.medicalNotes = medicalNotes;
    }

    public static Profile fromJson(JSONObject root) {
        JSONObject user = root.optJSONObject("user");
        JSONObject profile = root.optJSONObject("profile");

        return new Profile(
                user != null ? user.optInt("user_id", 0) : 0,
                JsonText.of(user, "full_name"),
                JsonText.of(user, "email"),
                JsonText.of(user, "phone_number"),
                JsonText.of(user, "user_role"),
                JsonText.of(profile, "emergency_contact"),
                JsonText.of(profile, "blood_type"),
                JsonText.of(profile, "medical_notes")
        );
    }
}
