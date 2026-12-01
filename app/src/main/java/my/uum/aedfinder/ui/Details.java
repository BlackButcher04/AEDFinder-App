package my.uum.aedfinder.ui;

import android.content.Context;
import android.content.Intent;

import my.uum.aedfinder.AedDetailActivity;
import my.uum.aedfinder.model.Aed;

/** Builds the intent that opens the AED detail screen from a list row. */
public final class Details {

    private Details() {
        // Utility class.
    }

    public static Intent intent(Context context, Aed aed) {
        Intent intent = new Intent(context, AedDetailActivity.class);
        intent.putExtra(AedDetailActivity.EXTRA_ID, aed.id);
        intent.putExtra(AedDetailActivity.EXTRA_NAME, aed.locationName);
        intent.putExtra(AedDetailActivity.EXTRA_BUILDING, aed.buildingName);
        intent.putExtra(AedDetailActivity.EXTRA_FLOOR, aed.floor);
        intent.putExtra(AedDetailActivity.EXTRA_STATUS, aed.status);
        intent.putExtra(AedDetailActivity.EXTRA_LAT, aed.latitude);
        intent.putExtra(AedDetailActivity.EXTRA_LNG, aed.longitude);
        intent.putExtra(AedDetailActivity.EXTRA_DISTANCE_KM, aed.distanceKm);

        return intent;
    }
}
