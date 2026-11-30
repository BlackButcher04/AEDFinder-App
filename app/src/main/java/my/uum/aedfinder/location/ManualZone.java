package my.uum.aedfinder.location;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The manual-location fallback (BUILD_PLAN section 6, alternative flow A1).
 *
 * <p>Indoor GPS lock is the normal case in a tutorial room, and the demo must
 * not die on it. These are real AED sites taken from the seeded registry, so
 * a report sent from a zone still resolves to a sensible nearest AED instead
 * of a fabricated coordinate.
 *
 * <p>Coordinates match {@code AED_LOCATION}; verified against the running API
 * ({@code GET /api/aed/search}). No accuracy figure is attached: a zone is a
 * human statement of "I am in this building", and inventing a metre value
 * would misrepresent it to the hospital.
 */
public final class ManualZone {

    public final String name;
    public final String detail;
    public final double latitude;
    public final double longitude;

    private ManualZone(String name, String detail, double latitude, double longitude) {
        this.name = name;
        this.detail = detail;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    /** Ordered by how likely a demo is to use them. */
    public static final List<ManualZone> CAMPUS = Collections.unmodifiableList(Arrays.asList(
            new ManualZone("Main Library", "Sultanah Bahiyah Library", 6.4631d, 100.5064d),
            new ManualZone("Sports Complex", "UUM Sports Centre", 6.4610d, 100.5092d),
            new ManualZone("University Health Centre", "Level 1 · Reception", 6.4598d, 100.5042d),
            new ManualZone("Student Centre", "Student Affairs Building", 6.4652d, 100.5081d)
    ));

    public String label() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
