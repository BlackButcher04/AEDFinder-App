package my.uum.aedfinder.terms;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The published Terms and Privacy Policy, and the record that the user
 * accepted them.
 *
 * <p>The policy (docs/TERMS_AND_PRIVACY.md in the server repository) is bundled
 * as an asset so it can be read offline, and its version is pinned here: a new
 * policy version must change {@link #VERSION}, which invalidates the stored
 * acceptance and re-asks.
 *
 * <p><strong>Limitation, and it matters legally:</strong> acceptance is stored
 * on the device only. The policy itself notes that consent is not yet recorded
 * server-side, so there is nothing to prove acceptance against. Recording it
 * needs a schema column and an API route - see the README.
 */
public final class Terms {

    public static final String VERSION = "1.0";
    public static final String EFFECTIVE = "1 December 2026";
    public static final String ASSET = "terms_and_privacy.md";

    private static final String PREFS = "aedfinder_terms";
    private static final String KEY_VERSION = "accepted_version";
    private static final String KEY_AT = "accepted_at";

    private Terms() {
        // Utility class.
    }

    public static boolean isAccepted(Context context) {
        return VERSION.equals(prefs(context).getString(KEY_VERSION, null));
    }

    /** Records acceptance of the current version, with a UTC timestamp. */
    public static void accept(Context context) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.UK);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));

        prefs(context).edit()
                .putString(KEY_VERSION, VERSION)
                .putString(KEY_AT, format.format(new Date()))
                .apply();
    }

    public static String acceptedAt(Context context) {
        return prefs(context).getString(KEY_AT, "");
    }

    public static String acceptedVersion(Context context) {
        return prefs(context).getString(KEY_VERSION, "");
    }

    public static void withdraw(Context context) {
        prefs(context).edit()
                .remove(KEY_VERSION)
                .remove(KEY_AT)
                .apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /**
     * Renders the policy for a phone: the source is Markdown wrapped at eighty
     * columns, so paragraphs are reflowed, headings keep their weight, bullets
     * become "•", and table pipes become spacing.
     *
     * <p>Shipping a Markdown library for one document would be absurd, and
     * showing it raw would break sentences mid-line on a 390dp screen.
     */
    public static CharSequence format(String markdown) {
        SpannableStringBuilder out = new SpannableStringBuilder();

        if (markdown == null) {
            return out;
        }

        StringBuilder paragraph = new StringBuilder();

        for (String rawLine : markdown.split("\n")) {
            String line = rawLine.trim();

            if (line.startsWith(">")) {
                line = line.replaceFirst("^>+\\s*", "").trim();
            }

            boolean rule = line.matches("^[-*_]{3,}$") || line.matches("^\\|?[-|: ]+\\|?$");

            if (rule) {
                continue;
            }

            boolean blank = line.isEmpty();
            boolean heading = line.startsWith("#");
            boolean table = line.startsWith("|");
            boolean bullet = line.startsWith("- ") || line.startsWith("* ");
            boolean numbered = line.matches("^\\d+\\.\\s.*");

            if (blank || heading || table || bullet || numbered) {
                flush(out, paragraph);

                if (blank) {
                    out.append("\n");
                } else if (heading) {
                    appendHeading(out, line);
                } else if (table) {
                    String row = clean(line.replace("|", "   "));

                    if (!row.isEmpty()) {
                        out.append(row).append("\n");
                    }
                } else if (bullet) {
                    out.append("• ").append(clean(line.substring(2))).append("\n");
                } else {
                    out.append(clean(line)).append("\n");
                }
            } else {
                if (paragraph.length() > 0) {
                    paragraph.append(' ');
                }

                paragraph.append(clean(line));
            }
        }

        flush(out, paragraph);

        return out;
    }

    private static void appendHeading(SpannableStringBuilder out, String line) {
        int level = 0;
        String text = line;

        while (text.startsWith("#")) {
            level++;
            text = text.substring(1).trim();
        }

        text = clean(text);

        if (text.isEmpty()) {
            return;
        }

        int start = out.length();
        out.append(text).append("\n");
        int end = out.length();

        out.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(
                new RelativeSizeSpan(level == 1 ? 1.45f : (level == 2 ? 1.18f : 1.03f)),
                start,
                end,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
    }

    private static void flush(SpannableStringBuilder out, StringBuilder paragraph) {
        if (paragraph.length() == 0) {
            return;
        }

        out.append(paragraph).append("\n\n");
        paragraph.setLength(0);
    }

    private static String clean(String value) {
        return value.replace("**", "").trim();
    }
}
