package my.uum.aedfinder;

import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import my.uum.aedfinder.location.FixProvider;
import my.uum.aedfinder.model.Aed;
import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.ui.AedAdapter;
import my.uum.aedfinder.ui.Details;
import my.uum.aedfinder.ui.TileMapView;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab 2 of 5 — Find AED (Figma M-05).
 *
 * <p>UC_03 (nearest) and UC_01 (keyword search) in one screen. The distance in
 * every card is the server's {@code distance_km}; this screen never computes
 * one of its own.
 *
 * <p>The design's map is a placeholder here: the app ships no tile renderer,
 * and a decorative map that could be mistaken for a real one would be worse
 * than saying so.
 */
public final class FindAedFragment extends Fragment implements FixProvider.Listener {

    private static final long FIX_TIMEOUT_MS = 4000L;
    private static final long SEARCH_DEBOUNCE_MS = 300L;
    private static final int REQ_LOCATION = 61;

    private final Handler handler = new Handler(Looper.getMainLooper());

    private AedFinderApp app;
    private FixProvider fixes;

    private AedAdapter adapter;
    private EditText searchInput;
    private ListView list;
    private TextView summary;
    private TextView chipNearest;
    private TextView chipAvailable;
    private TextView chipAll;
    private TileMapView map;
    private TextView attribution;
    private Location currentFix;

    private int filter = FILTER_NEAREST;
    private int generation;
    private double centreLat;
    private double centreLng;

    /** Sort by distance — the default. */
    private static final int FILTER_NEAREST = 0;

    /** Available stations only. */
    private static final int FILTER_AVAILABLE = 1;

    /** Every status, including units in use. */
    private static final int FILTER_ALL = 2;

    private final Runnable searchTask = new Runnable() {
        @Override
        public void run() {
            load();
        }
    };

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_find_aed, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        app = AedFinderApp.get(requireContext());
        fixes = new FixProvider(requireActivity());

        AppConfig config = app.config();
        centreLat = config.defaultLat;
        centreLng = config.defaultLng;

        searchInput = view.findViewById(R.id.findSearch);
        list = view.findViewById(R.id.findList);
        summary = view.findViewById(R.id.findSummary);
        chipNearest = view.findViewById(R.id.chipNearest);
        chipAvailable = view.findViewById(R.id.chipAvailable);
        chipAll = view.findViewById(R.id.chipAll);

        adapter = new AedAdapter(requireContext(), new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> {
            Aed chosen = adapter.getItem(position);

            if (chosen != null) {
                startActivity(Details.intent(requireContext(), chosen));
            }
        });

        map = view.findViewById(R.id.findMap);
        attribution = view.findViewById(R.id.findMapAttribution);

        map.configure(config.mapTileUrl, config.mapZoom);
        map.setCenter(centreLat, centreLng);

        if (config.mapAttribution.isEmpty()) {
            attribution.setVisibility(View.GONE);
        } else {
            attribution.setText(config.mapAttribution);
        }

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // Not needed.
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // Not needed.
            }

            @Override
            public void afterTextChanged(Editable s) {
                handler.removeCallbacks(searchTask);
                handler.postDelayed(searchTask, SEARCH_DEBOUNCE_MS);
            }
        });

        view.findViewById(R.id.findClear).setOnClickListener(v -> searchInput.setText(""));

        chipAvailable.setOnClickListener(v -> {
            filter = FILTER_AVAILABLE;
            bindChips();
            load();
        });

        chipAll.setOnClickListener(v -> {
            filter = FILTER_ALL;
            bindChips();
            load();
        });

        chipNearest.setOnClickListener(v -> {
            filter = FILTER_NEAREST;
            searchInput.setText("");
            bindChips();
            load();
        });

        bindChips();

        View banner = view.findViewById(R.id.findBanner);
        findViewById(view, R.id.findBannerEnable).setOnClickListener(v -> {
            if (FixProvider.hasPermission(requireContext())) {
                fixes.fetch(this, FIX_TIMEOUT_MS);

                return;
            }

            if (FixProvider.isBlocked(requireActivity())) {
                FixProvider.showBlockedDialog(requireActivity());

                return;
            }

            // The first-launch rationale is one-shot; this is the durable way
            // back to it for anyone who chose "Not now" (or reinstalled).
            new androidx.appcompat.app.AlertDialog.Builder(requireContext())
                    .setTitle(R.string.loc_rationale_title)
                    .setMessage(R.string.loc_rationale_body)
                    .setPositiveButton(R.string.loc_rationale_allow, (dialog, which) ->
                            fixes.requestChecked(REQ_LOCATION, () -> {
                                if (FixProvider.isBlocked(requireActivity())) {
                                    FixProvider.showBlockedDialog(requireActivity());
                                }
                            }))
                    .setNegativeButton(R.string.loc_rationale_later, null)
                    .show();
        });
        findViewById(view, R.id.findBannerZone).setOnClickListener(v -> {
            if (requireActivity() instanceof MainActivity) {
                ((MainActivity) requireActivity()).selectTab(R.id.tab_emergency);
            }
        });

        if (FixProvider.hasPermission(requireContext())) {
            fixes.fetch(this, FIX_TIMEOUT_MS);
        } else {
            banner.setVisibility(View.VISIBLE);
        }

        load();
    }

    private static View findViewById(View root, int id) {
        return root.findViewById(id);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQ_LOCATION) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED;

            if (granted) {
                fixes.fetch(this, FIX_TIMEOUT_MS);
            }

            if (getView() != null) {
                getView().findViewById(R.id.findBanner).setVisibility(
                        FixProvider.hasPermission(requireContext()) ? View.GONE : View.VISIBLE);
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacksAndMessages(null);

        if (fixes != null) {
            fixes.stop();
        }
    }

    // -------------------------------------------------------------- location

    @Override
    public void onFix(Location location, boolean fresh) {
        centreLat = location.getLatitude();
        centreLng = location.getLongitude();
        currentFix = location;

        if (map != null) {
            map.setCenter(centreLat, centreLng);
        }

        if (getView() != null) {
            getView().findViewById(R.id.findBanner).setVisibility(View.GONE);
        }

        load();
    }

    @Override
    public void onFailure(String reason) {
        // No fix: say so (M-15a) and keep showing the default-centre list.
        if (getView() != null) {
            getView().findViewById(R.id.findBanner).setVisibility(View.VISIBLE);
        }
    }

    // ------------------------------------------------------------------ load

    private void bindChips() {
        setChipSelected(chipNearest, filter == FILTER_NEAREST);
        setChipSelected(chipAvailable, filter == FILTER_AVAILABLE);
        setChipSelected(chipAll, filter == FILTER_ALL);
    }

    private static void setChipSelected(TextView chip, boolean selected) {
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_pill);
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    androidx.core.content.ContextCompat.getColor(chip.getContext(), R.color.primary_600)));
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(chip.getContext(), R.color.surface_0));
        } else {
            chip.setBackgroundResource(R.drawable.bg_chip_outline);
            chip.setBackgroundTintList(null);
            chip.setTextColor(androidx.core.content.ContextCompat.getColor(chip.getContext(), R.color.ink_600));
        }
    }

    private void load() {
        final int request = ++generation;
        final double lat = centreLat;
        final double lng = centreLng;
        final String query = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();

        summary.setText(R.string.find_loading);

        app.io().execute(() -> {
            try {
                List<Aed> results = query.isEmpty()
                        ? app.api().nearest(lat, lng, 10)
                        : app.api().search(lat, lng, query);

                app.main().post(() -> {
                    if (request == generation) {
                        render(results);
                    }
                });
            } catch (ApiException e) {
                app.main().post(() -> {
                    if (request == generation) {
                        summary.setText(e.getMessage());
                    }
                });
            }
        });
    }

    private void bindMapPins(List<Aed> visible) {
        if (map == null) {
            return;
        }

        List<TileMapView.Pin> pins = new ArrayList<>();

        for (Aed aed : visible) {
            int color;

            if (aed.isAvailable()) {
                color = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.success_700);
            } else if (Aed.STATUS_IN_USE.equals(aed.status)) {
                color = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.caution_700);
            } else {
                color = androidx.core.content.ContextCompat.getColor(requireContext(), R.color.ink_500);
            }

            pins.add(new TileMapView.Pin(aed.latitude, aed.longitude, color));
        }

        if (currentFix != null) {
            pins.add(new TileMapView.Pin(
                    currentFix.getLatitude(),
                    currentFix.getLongitude(),
                    androidx.core.content.ContextCompat.getColor(requireContext(), R.color.primary_600)
            ));
        }

        map.setPins(pins);
    }

    private void render(List<Aed> results) {
        List<Aed> visible = new ArrayList<>();
        boolean availableOnly = (filter == FILTER_AVAILABLE);

        for (Aed aed : results) {
            if (!availableOnly || aed.isAvailable()) {
                visible.add(aed);
            }
        }

        adapter.clear();
        adapter.addAll(visible);
        adapter.notifyDataSetChanged();

        bindMapPins(visible);

        if (visible.isEmpty()) {
            summary.setText(R.string.find_empty);

            return;
        }

        summary.setText(getString(R.string.find_summary, visible.size()));
    }
}
