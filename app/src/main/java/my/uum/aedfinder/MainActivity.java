package my.uum.aedfinder;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

/**
 * The single host for the five tabs from the Figma "02 · Screens" page:
 * Home · Find AED · Emergency · Alerts · Profile.
 *
 * <p>One activity, five fragments. The tab bar is 84dp with a 26dp top radius
 * per Foundations, and the content is inset by its height so no screen ends
 * underneath it.
 */
public final class MainActivity extends AppCompatActivity {

    private BottomNavigationView navigation;
    private int currentTab = R.id.tab_home;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        navigation = findViewById(R.id.bottom_nav);
        navigation.setOnItemSelectedListener(item -> {
            show(item.getItemId());

            return true;
        });

        if (savedInstanceState == null) {
            show(R.id.tab_home);
        } else {
            currentTab = navigation.getSelectedItemId();
        }
    }

    /** Used by the Home screen's SOS block and its "See all" link. */
    public void selectTab(int itemId) {
        if (navigation.getSelectedItemId() == itemId) {
            show(itemId);

            return;
        }

        navigation.setSelectedItemId(itemId);
    }

    private void show(int itemId) {
        boolean hasContent = getSupportFragmentManager().findFragmentById(R.id.content) != null;

        if (itemId == currentTab && hasContent) {
            return;
        }

        currentTab = itemId;

        Fragment fragment;

        // R.id values are not compile-time constants under non-final resource
        // ids, so a switch statement cannot be used here.
        if (itemId == R.id.tab_find_aed) {
            fragment = new FindAedFragment();
        } else if (itemId == R.id.tab_emergency) {
            fragment = new EmergencyFragment();
        } else if (itemId == R.id.tab_alerts) {
            fragment = new AlertsFragment();
        } else if (itemId == R.id.tab_profile) {
            fragment = new ProfileFragment();
        } else {
            fragment = new HomeFragment();
        }

        getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.content, fragment)
                .commit();
    }
}
