package my.uum.aedfinder.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.LruCache;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A small slippy map drawn from the raster template the server publishes
 * ({@code map.tile_url}), with no map SDK and no Google Play Services.
 *
 * <p>Why hand-rolled: this build machine is offline and no map library
 * (osmdroid, MapLibre, Mapbox) is in the Gradle cache, so adding one would make
 * the project unbuildable. The portal already draws a Leaflet map from the same
 * tile template, so the app and the portal show the same geography.
 *
 * <p>Deliberately static: no pan or pinch. The design shows a fixed map with
 * pins, and an emergency screen is a poor place for a gesture affordance. The
 * centre follows the user's position and the pins come from the list the screen
 * already fetched.
 *
 * <p>When tiles cannot be fetched the view says so once and stays blank; the
 * distance list beneath it remains authoritative. A map is enrichment, never
 * the thing an emergency depends on.
 */
public final class TileMapView extends View {

    private static final int TILE_PX = 256;
    private static final int CACHE_ENTRIES = 48;
    private static final int TIMEOUT_MS = 6000;

    /** One point to draw, in WGS84. */
    public static final class Pin {
        public final double latitude;
        public final double longitude;
        public final int color;

        public Pin(double latitude, double longitude, int color) {
            this.latitude = latitude;
            this.longitude = longitude;
            this.color = color;
        }
    }

    private final Paint tilePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint pinPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint messagePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint userPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final LruCache<String, Bitmap> memory = new LruCache<>(CACHE_ENTRIES);
    private final Set<String> inFlight = Collections.synchronizedSet(new HashSet<>());
    private final List<Pin> pins = new ArrayList<>();
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final File diskDir;

    private String template = "";
    private int zoom = 16;
    private double centerLat;
    private double centerLng;
    private boolean hasCenter;
    private boolean offline;
    private boolean anyTileDrawn;

    private final ScaleGestureDetector scaleDetector;
    private final GestureDetector tapDetector;
    private float lastTouchX;
    private float lastTouchY;
    private boolean zoomStepTaken;

    public TileMapView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);

        diskDir = new File(context.getCacheDir(), "tiles");
        tilePaint.setFilterBitmap(true);

        messagePaint.setColor(0xFF64748B);
        messagePaint.setTextSize(getResources().getDisplayMetrics().scaledDensity * 12f);
        messagePaint.setTextAlign(Paint.Align.CENTER);

        ringPaint.setColor(0xFFFFFFFF);
        ringPaint.setStyle(Paint.Style.STROKE);
        ringPaint.setStrokeWidth(dp(2f));

        userPaint.setColor(0xFF2563EB);
        userPaint.setStyle(Paint.Style.FILL);

        scaleDetector = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                // Tiles are a discrete grid, so zoom moves in whole levels and
                // only once per pinch gesture.
                if (zoomStepTaken) {
                    return true;
                }

                if (detector.getScaleFactor() > 1.25f) {
                    setZoom(zoom + 1);
                    zoomStepTaken = true;
                } else if (detector.getScaleFactor() < 0.8f) {
                    setZoom(zoom - 1);
                    zoomStepTaken = true;
                }

                return true;
            }

            @Override
            public void onScaleEnd(ScaleGestureDetector detector) {
                zoomStepTaken = false;
            }
        });

        tapDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                setZoom(zoom + 1);

                return true;
            }
        });

        setClickable(true);
        setFocusable(true);
    }

    // ------------------------------------------------------------------ gesture

    /**
     * Drag pans, pinch and double-tap zoom. No rotation and no fling: an
     * emergency screen should move exactly as much as the finger does.
     *
     * <p>{@code requestDisallowInterceptTouchEvent} matters because AED detail
     * puts this view inside a ScrollView — without it a vertical drag would
     * scroll the page instead of the map.
     */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        scaleDetector.onTouchEvent(event);
        tapDetector.onTouchEvent(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(true);
                }

                lastTouchX = event.getX();
                lastTouchY = event.getY();

                return true;

            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress()) {
                    panBy(event.getX() - lastTouchX, event.getY() - lastTouchY);
                }

                lastTouchX = event.getX();
                lastTouchY = event.getY();

                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (getParent() != null) {
                    getParent().requestDisallowInterceptTouchEvent(false);
                }

                return true;

            default:
                return true;
        }
    }

    /** Moves the centre by a pixel delta, in this zoom's Mercator space. */
    private void panBy(float dx, float dy) {
        if (!hasCenter) {
            return;
        }

        double worldX = worldX(centerLng) - dx;
        double worldY = worldY(centerLat) - dy;

        centerLng = lngFromWorldX(worldX);
        centerLat = latFromWorldY(worldY);

        // Wrap longitude, clamp latitude: the Mercator square ends at ±85.
        if (centerLng > 180d) {
            centerLng -= 360d;
        } else if (centerLng < -180d) {
            centerLng += 360d;
        }

        centerLat = Math.max(-85.05112878d, Math.min(85.05112878d, centerLat));
        invalidate();
    }

    private void setZoom(int newZoom) {
        this.zoom = Math.max(3, Math.min(19, newZoom));
        invalidate();
    }

    // ------------------------------------------------------------------ setup

    /** @param template raster template containing {@code {z}}, {@code {x}}, {@code {y}}. */
    public void configure(String template, int zoom) {
        this.template = template == null ? "" : template;
        this.zoom = Math.max(2, Math.min(19, zoom));
        invalidate();
    }

    public void setCenter(double latitude, double longitude) {
        this.centerLat = latitude;
        this.centerLng = longitude;
        this.hasCenter = true;
        invalidate();
    }

    public void setPins(List<Pin> newPins) {
        pins.clear();
        pins.addAll(newPins);
        invalidate();
    }

    public void clearPins() {
        pins.clear();
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        io.shutdownNow();
    }

    // ------------------------------------------------------------------- draw

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (template.isEmpty() || !hasCenter) {
            drawMessage(canvas, getContext().getString(my.uum.aedfinder.R.string.map_unavailable));

            return;
        }

        double centerX = worldX(centerLng);
        double centerY = worldY(centerLat);
        double left = centerX - getWidth() / 2d;
        double top = centerY - getHeight() / 2d;

        int maxTile = (1 << zoom) - 1;
        int firstX = (int) Math.floor(left / TILE_PX);
        int lastX = (int) Math.floor((left + getWidth()) / TILE_PX);
        int firstY = (int) Math.floor(top / TILE_PX);
        int lastY = (int) Math.floor((top + getHeight()) / TILE_PX);

        anyTileDrawn = false;

        for (int x = firstX; x <= lastX; x++) {
            for (int y = firstY; y <= lastY; y++) {
                if (x < 0 || y < 0 || x > maxTile || y > maxTile) {
                    continue;
                }

                String key = key(x, y);
                Bitmap tile = memory.get(key);

                if (tile != null) {
                    float px = (float) (x * TILE_PX - left);
                    float py = (float) (y * TILE_PX - top);
                    canvas.drawBitmap(tile, px, py, tilePaint);
                    anyTileDrawn = true;
                } else {
                    requestTile(x, y, key);
                }
            }
        }

        // Pins are drawn whether or not tiles arrived: a pin at the right
        // offset is still useful, and an empty map should not look broken.
        for (Pin pin : pins) {
            float px = (float) (worldX(pin.longitude) - left);
            float py = (float) (worldY(pin.latitude) - top);

            if (px < -40 || py < -40 || px > getWidth() + 40 || py > getHeight() + 40) {
                continue;
            }

            pinPaint.setColor(pin.color);
            canvas.drawCircle(px, py, dp(7f), pinPaint);
            canvas.drawCircle(px, py, dp(7f), ringPaint);
        }

        if (offline && !anyTileDrawn) {
            drawMessage(canvas, getContext().getString(my.uum.aedfinder.R.string.map_needs_connection));
        }
    }

    private void drawMessage(Canvas canvas, String text) {
        canvas.drawText(text, getWidth() / 2f, getHeight() / 2f, messagePaint);
    }

    // ------------------------------------------------------------- web mercator

    private double worldX(double longitude) {
        return (longitude + 180d) / 360d * (1L << zoom) * TILE_PX;
    }

    private double worldY(double latitude) {
        double clamped = Math.max(-85.05112878d, Math.min(85.05112878d, latitude));
        double sin = Math.sin(Math.toRadians(clamped));

        return (0.5d - Math.log((1d + sin) / (1d - sin)) / (4d * Math.PI))
                * (1L << zoom) * TILE_PX;
    }

    private double lngFromWorldX(double worldX) {
        return worldX / ((1L << zoom) * (double) TILE_PX) * 360d - 180d;
    }

    private double latFromWorldY(double worldY) {
        double n = Math.PI - (2d * Math.PI * worldY) / ((1L << zoom) * (double) TILE_PX);

        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    // ------------------------------------------------------------------ tiles

    private String key(int x, int y) {
        return zoom + "/" + x + "/" + y;
    }

    private void requestTile(int x, int y, final String key) {
        if (!inFlight.add(key)) {
            return;
        }

        final int tileX = x;
        final int tileY = y;

        io.execute(() -> {
            Bitmap bitmap = readDisk(key);

            if (bitmap == null) {
                bitmap = download(tileX, tileY);
            }

            final Bitmap loaded = bitmap;
            inFlight.remove(key);

            main.post(() -> {
                if (loaded != null) {
                    memory.put(key, loaded);
                    offline = false;
                    invalidate();
                } else {
                    offline = true;
                    invalidate();
                }
            });
        });
    }

    @Nullable
    private Bitmap download(int x, int y) {
        HttpURLConnection connection = null;

        try {
            String url = template
                    .replace("{z}", String.valueOf(zoom))
                    .replace("{x}", String.valueOf(x))
                    .replace("{y}", String.valueOf(y));

            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            connection.setRequestProperty("User-Agent", "AEDFinder/1.1 (coursework)");

            if (connection.getResponseCode() != 200) {
                return null;
            }

            try (InputStream in = connection.getInputStream()) {
                Bitmap bitmap = BitmapFactory.decodeStream(in);

                if (bitmap != null) {
                    writeDisk(key(x, y), bitmap);
                }

                return bitmap;
            }
        } catch (IOException e) {
            return null;
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    // Small, short-lived cache: enough to avoid refetching while scrolling, and
    // not a bulk pre-fetch, which the tile provider's terms do not allow.

    @Nullable
    private Bitmap readDisk(String key) {
        File file = diskFile(key);

        if (!file.exists()) {
            return null;
        }

        Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());

        return bitmap;
    }

    private void writeDisk(String key, Bitmap bitmap) {
        File file = diskFile(key);
        File parent = file.getParentFile();

        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            return;
        }

        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out);
        } catch (IOException ignored) {
            // A cache that cannot be written is not an error.
        }
    }

    private File diskFile(String key) {
        return new File(diskDir, key + ".png");
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
