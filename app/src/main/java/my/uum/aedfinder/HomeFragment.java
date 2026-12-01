package my.uum.aedfinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.card.MaterialCardView;

import my.uum.aedfinder.model.Aed;
import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;
import my.uum.aedfinder.ui.Badges;
import my.uum.aedfinder.ui.Details;

import java.util.List;
import java.util.Locale;

/**
 * Tab 1 of 5 — Home (Figma M-04).
 *
 * <p>Header greeting and avatar, the danger-tinted SOS block, a search entry
 * point, the nearest AED card and the CPR guide row. Everything here is
 * presentational except the nearest-AED lookup, which reuses
 * {@code GET /api/aed/nearest}.
 */
public final class HomeFragment extends Fragment {

    private AedFinderApp app;

    private TextView greeting;
    private TextView coords;
    private TextView avatar;
    private TextView badge;
    private TextView distance;
    private TextView aedName;
    private TextView aedFloor;
    private TextView empty;
    private MaterialCardView aedCard;
    private Aed nearest;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        app = AedFinderApp.get(requireContext());

        greeting = view.findViewById(R.id.homeGreeting);
        coords = view.findViewById(R.id.homeCoords);
        avatar = view.findViewById(R.id.homeAvatar);
        badge = view.findViewById(R.id.homeBadge);
        distance = view.findViewById(R.id.homeDistance);
        aedName = view.findViewById(R.id.homeAedName);
        aedFloor = view.findViewById(R.id.homeAedFloor);
        empty = view.findViewById(R.id.homeAedEmpty);
        aedCard = view.findViewById(R.id.homeAedCard);

        view.findViewById(R.id.homeSosButton).setOnClickListener(v -> openTab(R.id.tab_emergency));
        view.findViewById(R.id.homeSearch).setOnClickListener(v -> openTab(R.id.tab_find_aed));
        view.findViewById(R.id.homeSeeAll).setOnClickListener(v -> openTab(R.id.tab_find_aed));

        view.findViewById(R.id.homeGuideRow).setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CprGuideActivity.class)));

        aedCard.setOnClickListener(v -> {
            if (nearest != null) {
                startActivity(Details.intent(requireContext(), nearest));
            } else {
                openTab(R.id.tab_find_aed);
            }
        });

        bindIdentity();
        loadNearest();
    }

    @Override
    public void onResume() {
        super.onResume();
        bindIdentity();
    }

    private void openTab(int tabId) {
        if (requireActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).selectTab(tabId);
        }
    }

    // ---------------------------------------------------------------- header

    private void bindIdentity() {
        Session session = app.session();

        if (session.isSignedIn()) {
            greeting.setText(getString(R.string.home_greeting, firstName(session.fullName())));
            avatar.setText(initials(session.fullName()));
        } else {
            greeting.setText(R.string.home_greeting_guest);
            avatar.setText("ME");
        }

        AppConfig config = app.config();
        coords.setText(getString(
                R.string.home_location,
                String.format(Locale.UK, "%.4f", config.defaultLat),
                String.format(Locale.UK, "%.4f", config.defaultLng)
        ));
    }

    private static String firstName(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "";
        }

        return fullName.trim().split("\\s+")[0];
    }

    private static String initials(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            return "ME";
        }

        String[] parts = fullName.trim().split("\\s+");
        String first = parts[0].substring(0, 1);

        if (parts.length == 1) {
            return first.toUpperCase(Locale.UK);
        }

        return (first + parts[parts.length - 1].substring(0, 1)).toUpperCase(Locale.UK);
    }

    // ------------------------------------------------------------ nearest AED

    private void loadNearest() {
        empty.setVisibility(View.VISIBLE);
        empty.setText(R.string.home_loading);
        aedCard.setVisibility(View.GONE);

        AppConfig config = app.config();
        final double lat = config.defaultLat;
        final double lng = config.defaultLng;

        app.io().execute(() -> {
            try {
                List<Aed> nearest = app.api().nearest(lat, lng, 1);

                app.main().post(() -> bindNearest(nearest.isEmpty() ? null : nearest.get(0)));
            } catch (ApiException e) {
                app.main().post(() -> {
                    aedCard.setVisibility(View.GONE);
                    empty.setVisibility(View.VISIBLE);
                    empty.setText(e.getMessage());
                });
            }
        });
    }

    private void bindNearest(@Nullable Aed aed) {
        nearest = aed;

        if (aed == null) {
            aedCard.setVisibility(View.GONE);
            empty.setVisibility(View.VISIBLE);
            empty.setText(R.string.home_no_aed);

            return;
        }

        aedCard.setVisibility(View.VISIBLE);
        empty.setVisibility(View.GONE);

        Badges.apply(badge, aed.status);

        aedName.setText(aed.locationName.isEmpty() ? aed.buildingName : aed.locationName);
        aedFloor.setText(aed.floor.isEmpty() ? aed.buildingName : aed.floor);
        distance.setText(aed.distanceShort());
    }
}
