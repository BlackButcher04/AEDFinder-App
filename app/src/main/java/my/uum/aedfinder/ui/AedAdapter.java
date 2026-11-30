package my.uum.aedfinder.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import my.uum.aedfinder.R;
import my.uum.aedfinder.model.Aed;

import java.util.List;

/**
 * Renders the AED list. A {@link android.widget.ListView} rather than a
 * RecyclerView on purpose: the app never shows more than a handful of rows,
 * and this keeps the dependency list at "what the Studio template already
 * had".
 */
public final class AedAdapter extends ArrayAdapter<Aed> {

    private final LayoutInflater inflater;

    public AedAdapter(Context context, List<Aed> items) {
        super(context, R.layout.item_aed, items);
        this.inflater = LayoutInflater.from(context);
    }

    @NonNull
    @Override
    public View getView(int position, View convertView, @NonNull ViewGroup parent) {
        View view = (convertView != null) ? convertView : inflater.inflate(R.layout.item_aed, parent, false);
        Aed aed = getItem(position);

        TextView name = view.findViewById(R.id.aedName);
        TextView building = view.findViewById(R.id.aedBuilding);
        TextView floor = view.findViewById(R.id.aedFloor);
        TextView distance = view.findViewById(R.id.aedDistance);
        TextView status = view.findViewById(R.id.aedStatus);

        if (aed == null) {
            return view;
        }

        name.setText(aed.locationName);
        building.setText(aed.buildingName);
        floor.setText(aed.floor);
        distance.setText(aed.distanceLabel());

        bindStatus(status, aed.status);

        return view;
    }

    /**
     * Status is always a colour <em>and</em> a word: BUILD_PLAN Appendix A
     * requires that status is never conveyed by colour alone.
     */
    private void bindStatus(TextView chip, String status) {
        Context context = getContext();
        int background;
        int foreground = ContextCompat.getColor(context, R.color.white);
        int label;

        switch (status == null ? "" : status) {
            case Aed.STATUS_AVAILABLE:
                background = ContextCompat.getColor(context, R.color.success);
                label = R.string.status_available;
                break;
            case Aed.STATUS_IN_USE:
                background = ContextCompat.getColor(context, R.color.warning);
                // Amber with white text is below AA; use slate on amber.
                foreground = ContextCompat.getColor(context, R.color.text_strong);
                label = R.string.status_in_use;
                break;
            case Aed.STATUS_MAINT:
                background = ContextCompat.getColor(context, R.color.text_muted);
                label = R.string.status_maint;
                break;
            default:
                background = ContextCompat.getColor(context, R.color.border);
                foreground = ContextCompat.getColor(context, R.color.text_strong);
                label = R.string.status_available;
                break;
        }

        chip.setText(label);
        chip.setTextColor(foreground);
        chip.setBackgroundTintList(ColorStateList.valueOf(background));
    }
}
