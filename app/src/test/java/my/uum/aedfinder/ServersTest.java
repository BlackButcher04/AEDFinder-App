package my.uum.aedfinder;

import static org.junit.Assert.assertEquals;

import my.uum.aedfinder.util.Servers;

import org.junit.Test;

/**
 * The Server field accepts whatever the demonstrator has on their clipboard —
 * usually the portal URL from the slide's QR code, not an API origin. These
 * cases pin the rewrite that keeps the app pointed at the API.
 */
public class ServersTest {

    @Test
    public void portalLinkIsReducedToItsOrigin() {
        assertEquals(
                "https://demo-host.trycloudflare.com",
                Servers.origin("https://demo-host.trycloudflare.com/portal/login")
        );
    }

    @Test
    public void emulatorPortSurvives() {
        assertEquals("http://10.0.2.2:8080", Servers.origin("http://10.0.2.2:8080"));
        assertEquals("http://10.0.2.2:8080", Servers.origin("http://10.0.2.2:8080/"));
    }

    @Test
    public void schemeIsAddedWhenOmitted() {
        assertEquals("http://10.0.2.2:8080", Servers.origin("10.0.2.2:8080"));
    }

    @Test
    public void apiPathIsAlsoDropped() {
        assertEquals("https://host.example:8443", Servers.origin("https://host.example:8443/api/"));
    }

    @Test
    public void blankInputStaysBlank() {
        assertEquals("", Servers.origin(""));
        assertEquals("", Servers.origin("   "));
        assertEquals("", Servers.origin(null));
    }
}
