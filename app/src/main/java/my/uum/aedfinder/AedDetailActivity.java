package my.uum.aedfinder;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.ui.Badges;
import my.uum.aedfinder.ui.TileMapView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * AED detail (Figma M-06).
 *
 * <p>Opened from a card on Home or Find AED, carrying the row the list already
 * received, so no extra request is needed.
 *
 * <p>The design shows a walking route with turn-by-turn steps. The API exposes
 * coordinates, not a route, so the card states how to find the cabinet from
 * the data that is real (building and floor) rather than inventing directions.
 */
public final class AedDetailActivity extends AppCompatActivity {

    public static final String EXTRA_ID = "aed_id";
    public static final String EXTRA_NAME = "aed_name";
    public static final String EXTRA_BUILDING = "aed_building";
    public static final String EXTRA_FLOOR = "aed_floor";
    public static final String EXTRA_STATUS = "aed_status";
    public static final String EXTRA_LAT = "aed_lat";
    public static final String EXTRA_LNG = "aed_lng";
    public static final String EXTRA_DISTANCE_KM = "aed_distance_km";

    private double latitude;
    private double longitude;
    private String name;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_aed_detail);

        Intent intent = getIntent();

        int id = intent.getIntExtra(EXTRA_ID, 0);
        name = value(intent.getStringExtra(EXTRA_NAME));
        String building = value(intent.getStringExtra(EXTRA_BUILDING));
        String floor = value(intent.getStringExtra(EXTRA_FLOOR));
        String status = value(intent.getStringExtra(EXTRA_STATUS));
        latitude = intent.getDoubleExtra(EXTRA_LAT, 0d);
        longitude = intent.getDoubleExtra(EXTRA_LNG, 0d);
        double distanceKm = intent.getDoubleExtra(EXTRA_DISTANCE_KM, -1d);

        ((TextView) findViewById(R.id.detailOverline)).setText(getString(
                R.string.detail_overline,
                String.format(Locale.UK, "%03d", id)
        ));
        ((TextView) findViewById(R.id.detailTitle)).setText(name.isEmpty() ? building : name);
        ((TextView) findViewById(R.id.detailBuilding)).setText(building.isEmpty() ? name : building);
        ((TextView) findViewById(R.id.detailFloor)).setText(floor);
        ((TextView) findViewById(R.id.detailCoords)).setText(String.format(
                Locale.UK,
                "%.4f, %.4f",
                latitude,
                longitude
        ));

        Badges.apply(findViewById(R.id.detailBadge), status);

        TextView distance = findViewById(R.id.detailDistance);

        if (distanceKm < 0d) {
            distance.setVisibility(View.GONE);
        } else if (distanceKm < 0.01d) {
            distance.setText(R.string.detail_here);
        } else {
            distance.setText(getString(
                    R.string.detail_away,
                    String.format(Locale.UK, "%.1f km", distanceKm)
            ));
        }

        ((TextView) findViewById(R.id.detailHow)).setText(getString(
                R.string.detail_how_body,
                building.isEmpty() ? name : building,
                floor.isEmpty() ? getString(R.string.detail_floor) : floor
        ));

        findViewById(R.id.detailMaps).setOnClickListener(v -> openMaps());
        findViewById(R.id.detailCall).setOnClickListener(v -> dialEmergency());

        bindMap(status);
    }

    private void bindMap(String status) {
        TileMapView map = findViewById(R.id.detailMap);
        TextView attribution = findViewById(R.id.detailMapAttribution);

        AppConfig config = AedFinderApp.get(this).config();
        map.configure(config.mapTileUrl, config.mapZoom);
        map.setCenter(latitude, longitude);

        int color;

        if (my.uum.aedfinder.model.Aed.STATUS_AVAILABLE.equals(status)) {
            color = ContextCompat.getColor(this, R.color.success_700);
        } else if (my.uum.aedfinder.model.Aed.STATUS_IN_USE.equals(status)) {
            color = ContextCompat.getColor(this, R.color.caution_700);
        } else {
            color = ContextCompat.getColor(this, R.color.ink_500);
        }

        List<TileMapView.Pin> pins = new ArrayList<>();
        pins.add(new TileMapView.Pin(latitude, longitude, color));
        map.setPins(pins);

        if (config.mapAttribution.isEmpty()) {
            attribution.setVisibility(View.GONE);
        } else {
            attribution.setText(config.mapAttribution);
        }
    }

    private void openMaps() {
        Uri uri = Uri.parse("geo:" + latitude + "," + longitude
                + "?q=" + latitude + "," + longitude + "(" + Uri.encode(name) + ")");

        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.detail_open_maps, Toast.LENGTH_SHORT).show();
        }
    }

    private void dialEmergency() {
        String number = AedFinderApp.get(this).config().emergencyNumber;

        if (number == null || number.trim().isEmpty()) {
            number = "999";
        }

        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
    }

    private static String value(String raw) {
        return raw == null ? "" : raw;
    }
}
