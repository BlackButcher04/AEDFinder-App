package my.uum.aedfinder;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import my.uum.aedfinder.model.AppConfig;
import my.uum.aedfinder.net.ApiClient;
import my.uum.aedfinder.net.ApiException;
import my.uum.aedfinder.prefs.Session;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Process-wide singletons: one thread pool, one main-thread handler, one
 * session, one API client.
 *
 * <p>Threading is {@code ExecutorService} + {@code Handler(Looper.getMainLooper())}
 * as BUILD_PLAN section 6 requires. {@code AsyncTask} is gone from the
 * platform and is not used anywhere here.
 */
public final class AedFinderApp extends Application {

    private ExecutorService io;
    private Handler main;
    private Session session;
    private ApiClient api;

    private volatile AppConfig config = AppConfig.defaults();

    @Override
    public void onCreate() {
        super.onCreate();

        io = Executors.newFixedThreadPool(2);
        main = new Handler(Looper.getMainLooper());
        session = new Session(this);
        api = new ApiClient(session);

        // Warm the public config. Deliberately fire-and-forget: the SOS path
        // must work from the first tap even if the server is unreachable.
        io.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    config = api.bootstrap();
                } catch (ApiException e) {
                    // Keep the built-in defaults. No user-facing error: the
                    // config only tunes timeouts and the dial number.
                }
            }
        });
    }

    public static AedFinderApp get(Context context) {
        return (AedFinderApp) context.getApplicationContext();
    }

    public ExecutorService io() {
        return io;
    }

    public Handler main() {
        return main;
    }

    public Session session() {
        return session;
    }

    public ApiClient api() {
        return api;
    }

    public AppConfig config() {
        return config;
    }

    /** Called after a successful bootstrap fetch to drop the cached client. */
    public void replaceConfig(AppConfig updated) {
        if (updated != null) {
            this.config = updated;
        }
    }
}
