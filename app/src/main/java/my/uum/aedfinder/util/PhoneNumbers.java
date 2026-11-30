package my.uum.aedfinder.util;

/**
 * Phone-number rules shared by the UI and its unit test.
 *
 * <p>Kept free of Android imports so the JVM unit tests can exercise it
 * directly. The constraints mirror {@code AlertService::phone()} on the
 * server: strip everything but digits and a leading '+', then require
 * 7–20 characters. Validating on the client is a courtesy, not a control —
 * the server still enforces it.
 */
public final class PhoneNumbers {

    public static final int MIN_DIGITS = 7;
    public static final int MAX_DIGITS = 20;

    private PhoneNumbers() {
        // Utility class.
    }

    /** Digits and '+' only, as the server stores it. */
    public static String normalise(String value) {
        return value == null ? "" : value.replaceAll("[^0-9+]", "");
    }

    public static boolean isPlausible(String value) {
        String digits = normalise(value);

        return digits.length() >= MIN_DIGITS && digits.length() <= MAX_DIGITS;
    }
}
