package my.uum.aedfinder;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import my.uum.aedfinder.terms.Terms;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Terms and Privacy Policy, rendered from the bundled policy document.
 *
 * <p>It is shown from Log in, Register and Profile. Keeping the document as an
 * asset means the user can read it without a connection - which matters for a
 * policy they are being asked to accept before an emergency, not after.
 */
public final class TermsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_terms);

        ((TextView) findViewById(R.id.termsVersion))
                .setText(getString(R.string.terms_version_line, Terms.VERSION, Terms.EFFECTIVE));

        ((TextView) findViewById(R.id.termsBody)).setText(Terms.format(readAsset()));

        findViewById(R.id.termsClose).setOnClickListener(v -> finish());
    }

    private String readAsset() {
        try (InputStream in = getAssets().open(Terms.ASSET)) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int read;

            while ((read = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }

            return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return getString(R.string.terms_missing);
        }
    }
}
