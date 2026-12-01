package my.uum.aedfinder;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

/**
 * CPR &amp; AED guide (Figma M-14).
 *
 * <p>Static content, unchanged from the prototype: this app does not give
 * clinical advice of its own, and the wording here is the wording the design
 * ships. The 999 button is a dial intent, never an automatic call.
 */
public final class CprGuideActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cpr_guide);

        findViewById(R.id.cprCall).setOnClickListener(v -> {
            String number = AedFinderApp.get(this).config().emergencyNumber;

            if (number == null || number.trim().isEmpty()) {
                number = "999";
            }

            startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)));
        });
    }
}
