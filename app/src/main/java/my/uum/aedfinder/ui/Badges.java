package my.uum.aedfinder.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import my.uum.aedfinder.R;
import my.uum.aedfinder.model.Aed;

/**
 * Status badges, per the Figma component description:
 * AVAILABLE green, IN_USE orange, MAINT slate, PENDING red, ACTIVE blue,
 * CLOSED grey.
 *
 * <p>Foundations explains why this matters: the earlier prototype mapped
 * PENDING and IN_USE to the same amber, and CLOSED and AVAILABLE to the same
 * emerald, so a live emergency and a deployed AED looked identical. Each
 * state now carries its own hue, and the dot plus the word means status is
 * never conveyed by colour alone (BR-04, BR-06).
 */
public final class Badges {

    private Badges() {
        // Utility class.
    }

    public static void apply(TextView view, String status) {
        String value = (status == null) ? "" : status;

        int background;
        int foreground;
        int label;

        switch (value) {
            case Aed.STATUS_AVAILABLE:
                background = R.color.success_tint;
                foreground = R.color.success_700;
                label = R.string.status_available;
                break;
            case Aed.STATUS_IN_USE:
                background = R.color.caution_tint;
                foreground = R.color.caution_700;
                label = R.string.status_in_use;
                break;
            case Aed.STATUS_MAINT:
                background = R.color.line_100;
                foreground = R.color.ink_500;
                label = R.string.status_maint;
                break;
            case "PENDING":
                background = R.color.danger_tint;
                foreground = R.color.danger_700;
                label = R.string.status_pending;
                break;
            case "ACTIVE":
                background = R.color.primary_tint;
                foreground = R.color.primary_700;
                label = R.string.status_active;
                break;
            case "CLOSED":
                background = R.color.line_100;
                foreground = R.color.ink_500;
                label = R.string.status_closed;
                break;
            default:
                background = R.color.line_100;
                foreground = R.color.ink_500;
                label = R.string.status_unknown;
                break;
        }

        applyText(view, background, foreground, view.getContext().getString(label));
    }

    /**
     * Badge with an explicit tone. Used for non-domain states such as the
     * location source ("GPS ON" / "MANUAL"), which are not AED statuses and
     * must not borrow their semantics.
     */
    public static void applyText(TextView view, int backgroundRes, int foregroundRes, String text) {
        Context context = view.getContext();
        int fg = ContextCompat.getColor(context, foregroundRes);

        view.setText(text);
        view.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, backgroundRes)));
        view.setTextColor(fg);

        Drawable dot = AppCompatResources.getDrawable(context, R.drawable.ic_dot);

        if (dot != null) {
            Drawable tinted = DrawableCompat.wrap(dot.mutate());
            DrawableCompat.setTint(tinted, fg);

            int size = context.getResources().getDimensionPixelSize(R.dimen.badge_dot);
            tinted.setBounds(0, 0, size, size);

            view.setCompoundDrawablesRelative(tinted, null, null, null);
        }
    }
}
