package my.uum.aedfinder;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * Tab 4 of 5 — Alerts (Figma M-11).
 *
 * <p>Present as a stated placeholder: the API exposes a single alert by id and
 * no list of a reporter's alerts, so an empty list here would be a lie and a
 * hard-coded sample would be worse. The screen says what is missing.
 */
public final class AlertsFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_alerts, container, false);
    }
}
