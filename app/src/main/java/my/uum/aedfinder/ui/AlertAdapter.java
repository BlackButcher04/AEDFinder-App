package my.uum.aedfinder.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import my.uum.aedfinder.R;
import my.uum.aedfinder.model.AlertRow;

import java.util.List;

/** Rows on the Alerts tab: what was sent, and what the hospital did next. */
public final class AlertAdapter extends ArrayAdapter<AlertRow> {

    private final LayoutInflater inflater;

    public AlertAdapter(Context context, List<AlertRow> items) {
        super(context, R.layout.item_alert, items);
        this.inflater = LayoutInflater.from(context);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        View view = (convertView != null) ? convertView : inflater.inflate(R.layout.item_alert, parent, false);
        AlertRow row = getItem(position);

        if (row == null) {
            return view;
        }

        TextView ref = view.findViewById(R.id.alertRef);
        TextView badge = view.findViewById(R.id.alertBadge);
        TextView incident = view.findViewById(R.id.alertIncident);
        TextView meta = view.findViewById(R.id.alertMeta);
        TextView dispatch = view.findViewById(R.id.alertDispatch);

        ref.setText(row.reference());
        Badges.apply(badge, row.status);
        incident.setText(incidentLabel(row.incidentType));

        String where = row.nearestAedName.isEmpty() ? "" : row.nearestAedName + " · ";
        meta.setText(where + row.when());

        if (row.ambulanceUnit.isEmpty()) {
            if (row.dispatchStatus.isEmpty()) {
                dispatch.setText(R.string.alerts_no_dispatch);
            } else {
                dispatch.setText(row.dispatchStatus);
            }
        } else {
            dispatch.setText(getContext().getString(R.string.sent_dispatch, row.ambulanceUnit));
        }

        return view;
    }

    /** The API sends the enum value; the screen shows the label from the design. */
    private String incidentLabel(String code) {
        String[] labels = getContext().getResources().getStringArray(R.array.incident_labels);

        switch (code) {
            case "CARDIAC_ARREST":
                return labels[0];
            case "UNRESPONSIVE":
                return labels[1];
            case "MEDICAL_EMERGENCY":
                return labels[2];
            default:
                return labels[3];
        }
    }
}
