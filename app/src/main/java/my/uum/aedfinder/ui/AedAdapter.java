package my.uum.aedfinder.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;

import my.uum.aedfinder.R;
import my.uum.aedfinder.model.Aed;

import java.util.List;

/**
 * Renders AED cards for the Find AED list.
 *
 * <p>A {@link android.widget.ListView} rather than a RecyclerView: the list is
 * never longer than a dozen rows and this keeps the dependency set to what the
 * Studio template already shipped.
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

        if (aed == null) {
            return view;
        }

        TextView badge = view.findViewById(R.id.aedBadge);
        TextView distance = view.findViewById(R.id.aedDistance);
        TextView name = view.findViewById(R.id.aedName);
        TextView floor = view.findViewById(R.id.aedFloor);

        Badges.apply(badge, aed.status);

        distance.setText(aed.distanceShort());

        String title = aed.locationName.isEmpty() ? aed.buildingName : aed.locationName;
        name.setText(title);

        String sub = aed.floor.isEmpty() ? aed.buildingName : aed.floor;
        floor.setText(sub);

        return view;
    }
}
