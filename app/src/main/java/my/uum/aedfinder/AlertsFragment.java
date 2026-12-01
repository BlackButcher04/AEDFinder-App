package my.uum.aedfinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import my.uum.aedfinder.model.AlertRow;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;
import my.uum.aedfinder.ui.AlertAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab 4 of 5 — Alerts (Figma M-11).
 *
 * <p>Lists the signed-in reporter's own alerts from {@code GET /api/alerts},
 * newest first, and opens the existing alert screen for one of them.
 *
 * <p>A guest sees why the list is empty rather than an empty list: their
 * reports have no reporter id, so there is nothing to match against. That is a
 * privacy property of the design, not a missing feature.
 */
public final class AlertsFragment extends Fragment {

    private AedFinderApp app;
    private Session session;

    private AlertAdapter adapter;
    private ListView list;
    private TextView empty;
    private TextView guestNote;
    private ProgressBar progress;
    private View signIn;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_alerts, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        app = AedFinderApp.get(requireContext());
        session = app.session();

        list = view.findViewById(R.id.alertsList);
        empty = view.findViewById(R.id.alertsEmpty);
        guestNote = view.findViewById(R.id.alertsGuestNote);
        progress = view.findViewById(R.id.alertsProgress);
        signIn = view.findViewById(R.id.alertsSignIn);

        adapter = new AlertAdapter(requireContext(), new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> open(adapter.getItem(position)));

        signIn.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), LoginActivity.class)));
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!session.isSignedIn()) {
            showGuestState();

            return;
        }

        showLoadingState();

        app.io().execute(() -> {
            try {
                List<AlertRow> rows = app.api().myAlerts();
                app.main().post(() -> render(rows));
            } catch (ApiException e) {
                app.main().post(() -> {
                    progress.setVisibility(View.GONE);
                    list.setVisibility(View.GONE);

                    if (e.httpStatus() == 401) {
                        showGuestState();

                        return;
                    }

                    empty.setVisibility(View.VISIBLE);
                    empty.setText(e.getMessage());
                });
            }
        });
    }

    private void render(List<AlertRow> rows) {
        progress.setVisibility(View.GONE);
        signIn.setVisibility(View.GONE);
        guestNote.setVisibility(View.GONE);

        adapter.clear();
        adapter.addAll(rows);
        adapter.notifyDataSetChanged();

        boolean isEmpty = rows.isEmpty();
        empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);

        if (isEmpty) {
            empty.setText(R.string.alerts_empty);
        }
    }

    private void showGuestState() {
        progress.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        signIn.setVisibility(View.VISIBLE);
        guestNote.setVisibility(View.VISIBLE);
    }

    private void showLoadingState() {
        progress.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);
        list.setVisibility(View.GONE);
        signIn.setVisibility(View.GONE);
        guestNote.setVisibility(View.GONE);
    }

    private void open(@Nullable AlertRow row) {
        if (row == null) {
            return;
        }

        Intent intent = new Intent(requireContext(), AlertSentActivity.class);
        intent.putExtra(AlertSentActivity.EXTRA_ALERT_ID, row.alertId);
        intent.putExtra(AlertSentActivity.EXTRA_ALERT_REF, row.reference());
        intent.putExtra(AlertSentActivity.EXTRA_STATUS, row.status);
        intent.putExtra(AlertSentActivity.EXTRA_INCIDENT, row.incidentType);
        intent.putExtra(AlertSentActivity.EXTRA_CAN_POLL, true);

        if (!row.nearestAedName.isEmpty()) {
            intent.putExtra(AlertSentActivity.EXTRA_AED_NAME, row.nearestAedName);
            intent.putExtra(AlertSentActivity.EXTRA_AED_FLOOR, row.nearestAedFloor);
        }

        startActivity(intent);
    }
}
