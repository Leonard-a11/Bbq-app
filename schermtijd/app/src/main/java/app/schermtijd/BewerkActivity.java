package app.schermtijd;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Build;
import android.os.Bundle;
import android.window.OnBackInvokedDispatcher;

/** Scherm met een knop Bewaren, dat bij teruggaan waarschuwt als er nog iets niet bewaard is. */
abstract class BewerkActivity extends Activity {
    /** Alles wat te wijzigen is als tekst; verschilt dit van het begin, dan is er iets gewijzigd. */
    abstract String inhoud();

    abstract void bewaar();

    private String begin;

    /** Aanroepen als het scherm gevuld is. */
    void beginBewerken(Bundle b) { begin = b == null ? inhoud() : b.getString("begin"); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::terug);
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("begin", begin);
    }

    /** Voor oudere Android-versies; nieuwere gebruiken de terugactie uit onCreate. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() { terug(); }

    void terug() {
        if (inhoud().equals(begin)) {
            finish();
            return;
        }
        new AlertDialog.Builder(this).setMessage("Wijzigingen bewaren?")
                .setPositiveButton("Bewaren", (d, w) -> bewaar())
                .setNegativeButton("Niet bewaren", (d, w) -> finish())
                .setNeutralButton("Annuleren", null).show();
    }
}
