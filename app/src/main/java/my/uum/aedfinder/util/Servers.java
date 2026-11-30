package my.uum.aedfinder.util;

import java.net.MalformedURLException;
import java.net.URL;

/**
 * Normalises whatever the user pastes into the "Server" field into a bare
 * origin.
 *
 * <p>People paste the portal link, not an API origin: the QR code on the
 * slide encodes {@code https://host/portal/login}, and that is the URL a
 * demonstrator has on their clipboard. Handing that to {@code HttpURLConnection}
 * produces {@code https://host/portal/login/api/alerts}, which the portal
 * answers with its HTML login page and **HTTP 200** — so the client receives a
 * successful response that is not JSON, and reports a confusing parse error
 * instead of the real mistake.
 *
 * <p>Keeping only scheme + host + port means the app talks to the API no
 * matter which page of the portal was copied.
 */
public final class Servers {

    private Servers() {
        // Utility class.
    }

    /**
     * @return {@code scheme://host[:port]}, or "" for empty input. A string
     *         that cannot be parsed is returned unchanged, so the network
     *         call can report a connection error rather than the UI silently
     *         rewriting what the user typed into something else.
     */
    public static String origin(String raw) {
        if (raw == null) {
            return "";
        }

        String value = raw.trim();

        if (value.isEmpty()) {
            return "";
        }

        if (!value.startsWith("http://") && !value.startsWith("https://")) {
            value = "http://" + value;
        }

        try {
            URL url = new URL(value);
            String scheme = url.getProtocol();
            String host = url.getHost();

            if (host == null || host.isEmpty()) {
                return value;
            }

            int port = url.getPort();

            return (port > 0)
                    ? scheme + "://" + host + ":" + port
                    : scheme + "://" + host;
        } catch (MalformedURLException e) {
            return value;
        }
    }
}
