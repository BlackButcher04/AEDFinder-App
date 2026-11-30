package my.uum.aedfinder;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import my.uum.aedfinder.location.ManualZone;
import my.uum.aedfinder.util.PhoneNumbers;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * Plain JVM tests. No Android framework, no emulator, no network: these run
 * on every build in milliseconds.
 */
public class ManualZoneTest {

    @Test
    public void campusZonesAreUsableCoordinates() {
        assertFalse("The fallback must offer somewhere to send an SOS from.",
                ManualZone.CAMPUS.isEmpty());

        for (ManualZone zone : ManualZone.CAMPUS) {
            assertTrue("Zone needs a name", zone.name != null && !zone.name.trim().isEmpty());
            assertTrue("Zone needs a detail line", zone.detail != null && !zone.detail.trim().isEmpty());

            // (0,0) is the server's "failed fix" sentinel, and UUM is in
            // northern Peninsular Malaysia. A typo here would send a real
            // alert to the Gulf of Guinea.
            assertTrue("Latitude outside Malaysia: " + zone.name, zone.latitude > 0.5d && zone.latitude < 8.0d);
            assertTrue("Longitude outside Malaysia: " + zone.name, zone.longitude > 99.0d && zone.longitude < 120.0d);
        }
    }

    @Test
    public void zonesAreDistinct() {
        Set<String> names = new HashSet<>();

        for (ManualZone zone : ManualZone.CAMPUS) {
            assertTrue("Duplicate zone: " + zone.name, names.add(zone.name));
        }
    }

    @Test
    public void phoneRulesMatchTheServer() {
        assertTrue(PhoneNumbers.isPlausible("+60123456789"));
        assertTrue(PhoneNumbers.isPlausible("012-345 6789"));
        assertFalse(PhoneNumbers.isPlausible("12345"));
        assertFalse(PhoneNumbers.isPlausible(""));
        assertFalse(PhoneNumbers.isPlausible(null));
        assertEquals("+60123456789", PhoneNumbers.normalise("+60 12-345 6789"));
    }
}
