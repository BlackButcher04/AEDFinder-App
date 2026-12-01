package my.uum.aedfinder.location;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import androidx.appcompat.app.AlertDialog;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import my.uum.aedfinder.R;

import java.util.List;

/**
 * Location without Google Play Services.
 *
 * <p>BUILD_PLAN section 6: use {@code LocationManager}, not
 * {@code FusedLocationProviderClient}. No Play Services dependency means the
 * app runs on an emulator without GMS and on any borrowed phone, and it is
 * the OS service the course is actually about.
 *
 * <p>Strategy, in the order that matters for a demo:
 * <ol>
 *   <li>Deliver the best <em>last known</em> fix immediately, if there is
 *       one. An instant, slightly stale coordinate beats a spinner.</li>
 *   <li>Then ask for a single fresh fix from GPS and NETWORK, with a
 *       timeout. A fresh fix replaces the stale one when it lands.</li>
 *   <li>If neither exists, say so plainly so the caller can fall back to a
 *       manual zone.</li>
 * </ol>
 */
public final class FixProvider {

    public interface Listener {
        /** @param fresh false for a last-known fix, true for a live one. */
        void onFix(Location location, boolean fresh);

        /** @param reason one of {@link #REASON_PERMISSION}, {@link #REASON_TIMEOUT}, {@link #REASON_UNAVAILABLE}. */
        void onFailure(String reason);
    }

    public static final String REASON_PERMISSION = "permission";
    public static final String REASON_TIMEOUT = "timeout";
    public static final String REASON_UNAVAILABLE = "unavailable";

    private static final String TAG = "FixProvider";

    private static final String PERMISSION_PREFS = "aedfinder_location";
    private static final String KEY_REQUESTED = "permission_requested";
    private static final String KEY_DENIALS = "denials";

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private LocationManager locationManager;
    private LocationListener locationListener;
    private boolean stopped;
    private boolean freshDelivered;

    public FixProvider(Activity activity) {
        this.activity = activity;
    }

    // ----------------------------------------------------------- permission

    public static boolean hasPermission(Context context) {
        return ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * Requests both permissions. Both are declared because Android 12+
     * silently ignores a fine-location request made alone.
     */
    public void requestPermission(int requestCode) {
        // Records that the prompt has actually been shown at least once, which
        // is what makes isBlocked() trustworthy later.
        activity.getSharedPreferences(PERMISSION_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_REQUESTED, true)
                .apply();

        ActivityCompat.requestPermissions(
                activity,
                new String[]{
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                },
                requestCode
        );
    }

    // ---------------------------------------------------------------- fixes

    /** Start looking for a fix. May call the listener twice (stale, then fresh). */
    public void fetch(final Listener listener, final long timeoutMs) {
        if (!hasPermission(activity)) {
            listener.onFailure(REASON_PERMISSION);
            return;
        }

        locationManager = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);

        if (locationManager == null) {
            listener.onFailure(REASON_UNAVAILABLE);
            return;
        }

        Location lastKnown = bestLastKnown();

        if (lastKnown != null) {
            listener.onFix(lastKnown, false);
        }

        startFreshRequests(listener, timeoutMs);
    }

    /** Stops listening. Safe to call repeatedly. */
    public void stop() {
        stopped = true;

        if (locationManager != null && locationListener != null) {
            try {
                locationManager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
                // Permission revoked mid-flight; nothing left to remove.
            }
        }

        handler.removeCallbacksAndMessages(null);
    }

    private Location bestLastKnown() {
        Location best = null;

        for (String provider : new String[]{
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
        }) {
            try {
                Location candidate = locationManager.getLastKnownLocation(provider);

                if (candidate == null) {
                    continue;
                }

                if (best == null || candidate.getTime() > best.getTime()) {
                    best = candidate;
                }
            } catch (SecurityException e) {
                Log.w(TAG, "No permission for " + provider);
            } catch (IllegalArgumentException e) {
                // Provider not present on this device (emulator, tablet).
                Log.w(TAG, "Provider unavailable: " + provider);
            }
        }

        return best;
    }

    private void startFreshRequests(final Listener listener, long timeoutMs) {
        stopped = false;
        freshDelivered = false;

        locationListener = new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                if (stopped || freshDelivered) {
                    return;
                }

                freshDelivered = true;
                stop();
                listener.onFix(location, true);
            }

            @Override
            public void onProviderDisabled(String provider) {
                // Keep waiting for the other provider; the timeout decides.
            }

            @Override
            public void onProviderEnabled(String provider) {
                // Nothing to do: the request already covers this provider.
            }

            @Override
            public void onStatusChanged(String provider, int status, Bundle extras) {
                // Deprecated in API 30, still part of the interface at minSdk 24.
            }
        };

        boolean requested = false;
        requested |= requestUpdates(LocationManager.GPS_PROVIDER);
        requested |= requestUpdates(LocationManager.NETWORK_PROVIDER);

        if (!requested) {
            // No provider would accept a request: the stale fix, if any, is
            // the best that can be done.
            if (!freshDelivered) {
                listener.onFailure(REASON_UNAVAILABLE);
            }

            return;
        }

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (freshDelivered || stopped) {
                    return;
                }

                stop();

                // No live fix arrived. The caller already received a stale
                // one if it existed, so this only fires when there was none.
                listener.onFailure(REASON_TIMEOUT);
            }
        }, timeoutMs);
    }

    private boolean requestUpdates(String provider) {
        try {
            locationManager.requestLocationUpdates(
                    provider,
                    0L,
                    0f,
                    locationListener,
                    Looper.getMainLooper()
            );
            return true;
        } catch (SecurityException e) {
            return false;
        } catch (IllegalArgumentException e) {
            // Provider absent on this device.
            return false;
        }
    }

    /** True when the device has any usable provider at all. */
    public boolean hasProviders() {
        LocationManager manager = (LocationManager) activity.getSystemService(Context.LOCATION_SERVICE);

        if (manager == null) {
            return false;
        }

        List<String> providers = manager.getProviders(true);
        return providers != null && !providers.isEmpty();
    }

    // --------------------------------------------------------- denied for good

    /**
     * True when Android has stopped offering the prompt.
     *
     * <p>Counting denials is used rather than
     * {@code shouldShowRequestPermissionRationale}, because on Android 11+ that
     * method keeps returning {@code true} after the system has already
     * suppressed the dialog — which made the button look broken while doing
     * nothing. Two denials is the documented point where the platform stops
     * asking.
     */
    public static boolean isBlocked(Activity activity) {
        if (hasPermission(activity)) {
            return false;
        }

        android.content.SharedPreferences prefs = activity
                .getSharedPreferences(PERMISSION_PREFS, Context.MODE_PRIVATE);

        return prefs.getBoolean(KEY_REQUESTED, false) && prefs.getInt(KEY_DENIALS, 0) >= 2;
    }

    /**
     * Requests the permission, then checks what actually happened.
     *
     * <p>When Android has already stopped offering the prompt it may return
     * without invoking {@code onRequestPermissionsResult} at all, so relying on
     * the callback leaves a button that appears to do nothing. The check runs
     * shortly after, records the denial, and hands control back to the caller.
     */
    public void requestChecked(final int requestCode, final Runnable onStillDenied) {
        requestPermission(requestCode);

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (hasPermission(activity)) {
                    return;
                }

                recordDenial(activity);

                if (onStillDenied != null) {
                    onStillDenied.run();
                }
            }
        }, 1500L);
    }

    /** Called by a screen when the user declined the system prompt. */
    public static void recordDenial(Activity activity) {
        android.content.SharedPreferences prefs = activity
                .getSharedPreferences(PERMISSION_PREFS, Context.MODE_PRIVATE);

        prefs.edit().putInt(KEY_DENIALS, prefs.getInt(KEY_DENIALS, 0) + 1).apply();
    }

    /**
     * Explains that only the system settings can grant the permission now.
     * A button that silently does nothing is worse than one that says why.
     */
    public static void showBlockedDialog(final Activity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.perm_blocked_title)
                .setMessage(R.string.perm_blocked_body)
                .setPositiveButton(R.string.perm_open_settings, (dialog, which) -> openSettings(activity))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    public static void openSettings(Activity activity) {
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null)
        );
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(intent);
    }
}
