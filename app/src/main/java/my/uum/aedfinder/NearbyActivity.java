package my.uum.aedfinder;

import android.location.Location;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.location.FixProvider;
import my.uum.aedfinder.model.Aed;
import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.ui.AedAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * Screen 4 of 4: Nearby AED list.
 *
 * <p>UC_03 (proximity, no alert) and UC_01 (keyword search) in one screen.
 * The distance shown is always the server's {@code distance_km}: BUILD_PLAN
 * forbids computing it on the client, and doing so would make the app and the
 * portal disagree about the same AED.
 */
public final class NearbyActivity extends AppCompatActivity implements FixProvider.Listener {

    private static final long FIX_TIMEOUT_MS = 4000L;

    private FixProvider fixes;
    private AedAdapter adapter;
    private ListView list;
    private TextView empty;
    private TextView statusText;
    private EditText searchInput;

    private Location fix;
    private double centreLat;
    private double centreLng;
    private boolean usingDefaults = true;
    private boolean loading;
    private boolean reloadPending;
    private String lastQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_nearby);

        fixes = new FixProvider(this);

        list = findViewById(R.id.nearbyList);
        empty = findViewById(R.id.nearbyEmpty);
        statusText = findViewById(R.id.nearbyStatus);
        searchInput = findViewById(R.id.nearbySearch);

        adapter = new AedAdapter(this, new ArrayList<>());
        list.setAdapter(adapter);

        AppConfig config = AedFinderApp.get(this).config();
        centreLat = config.defaultLat;
        centreLng = config.defaultLng;

        findViewById(R.id.nearbySearchButton).setOnClickListener(v -> load(searchInput.getText().toString()));
        findViewById(R.id.nearbyRefresh).setOnClickListener(v -> refresh());

        if (FixProvider.hasPermission(this)) {
            fixes.fetch(this, FIX_TIMEOUT_MS);
        } else {
            statusText.setText(R.string.nearby_using_default);
        }

        load("");
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        fixes.stop();
    }

    // -------------------------------------------------------------- location

    @Override
    public void onFix(Location location, boolean fresh) {
        fix = location;
        centreLat = location.getLatitude();
        centreLng = location.getLongitude();
        usingDefaults = false;

        statusText.setText(R.string.nearby_using_fix);
        load(searchInput.getText().toString());
    }

    @Override
    public void onFailure(String reason) {
        // A stale fix may already have been delivered (onFix), after which the
        // "no fresh fix" timeout still fires. Saying "No GPS fix" at that point
        // would contradict the rows on screen, so only report a missing fix
        // when there never was one.
        if (fix != null) {
            return;
        }

        // Defaults are already loaded; say so rather than showing an error.
        statusText.setText(R.string.nearby_using_default);
    }

    // ----------------------------------------------------------------- load

    private void refresh() {
        load(searchInput.getText().toString());
    }

    private void load(String query) {
        String term = query == null ? "" : query.trim();

        if (loading) {
            // A fix landed while the first lookup was in flight; re-run once
            // it finishes rather than dropping the newer, better location.
            reloadPending = true;
            lastQuery = term;
            return;
        }

        loading = true;
        empty.setVisibility(View.GONE);
        statusText.setText(R.string.nearby_loading);

        final double lat = centreLat;
        final double lng = centreLng;

        AedFinderApp.get(this).io().execute(() -> {
            try {
                List<Aed> results = term.isEmpty()
                        ? AedFinderApp.get(this).api().nearest(lat, lng, 10)
                        : AedFinderApp.get(this).api().search(lat, lng, term);

                AedFinderApp.get(this).main().post(() -> render(results));
            } catch (ApiException e) {
                AedFinderApp.get(this).main().post(() -> {
                    loading = false;
                    statusText.setText(e.getMessage());
                    rerunIfPending();
                });
            }
        });
    }

    private void rerunIfPending() {
        if (reloadPending) {
            reloadPending = false;
            load(lastQuery);
        }
    }

    private void render(List<Aed> results) {
        loading = false;

        adapter.clear();
        adapter.addAll(results);
        adapter.notifyDataSetChanged();

        boolean isEmpty = results.isEmpty();
        empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        list.setVisibility(isEmpty ? View.GONE : View.VISIBLE);

        if (isEmpty) {
            statusText.setText(R.string.nearby_empty);
            rerunIfPending();
            return;
        }

        String prefix = usingDefaults
                ? getString(R.string.nearby_using_default)
                : getString(R.string.nearby_using_fix);

        statusText.setText(prefix + " · " + getString(R.string.nearby_count, results.size()));
        rerunIfPending();
    }
}
