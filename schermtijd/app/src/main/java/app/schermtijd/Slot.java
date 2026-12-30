package app.schermtijd;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.function.Consumer;

/** Pincode voor alles wat een beperking losser maakt. Zonder ingestelde pincode altijd open. */
class Slot {
    private static final long BLIJFT_OPEN = 2 * 60_000L, WACHT = 60_000L;
    private static long openTot, wachtTot;
    private static int mis;

    static boolean open(Context c) {
        return Regels.van(c).pin.isEmpty() || SystemClock.elapsedRealtime() < openTot;
    }

    static void dicht() { openTot = 0; }

    /** Voert doe uit, zo nodig pas na de juiste pincode. */
    static void vraag(Context c, Runnable doe) { vraag(c, false, doe); }

    static void vraag(Context c, boolean overlay, Runnable doe) {
        if (open(c)) {
            doe.run();
            return;
        }
        invoer(c, "Pincode", overlay, code -> {
            long nu = SystemClock.elapsedRealtime();
            if (nu < wachtTot) {
                Toast.makeText(c, "Te vaak fout. Probeer het over een minuut weer.", Toast.LENGTH_LONG).show();
            } else if (klopt(Regels.van(c).pin, code)) {
                mis = 0;
                openTot = nu + BLIJFT_OPEN;
                doe.run();
            } else {
                if (++mis >= 5) {
                    mis = 0;
                    wachtTot = nu + WACHT;
                }
                Toast.makeText(c, "Verkeerde pincode", Toast.LENGTH_SHORT).show();
            }
        });
    }

    static void start(Activity a, Intent i) { vraag(a, () -> a.startActivity(i)); }

    /** Laat een nieuwe pincode kiezen (twee keer invoeren). */
    static void kies(Context c, Runnable klaar) {
        invoer(c, "Nieuwe pincode (minstens 4 cijfers)", false, een -> {
            if (een.length() < 4) {
                Toast.makeText(c, "Kies minstens 4 cijfers", Toast.LENGTH_SHORT).show();
                return;
            }
            invoer(c, "Herhaal de pincode", false, twee -> {
                if (!een.equals(twee)) {
                    Toast.makeText(c, "De pincodes zijn niet gelijk", Toast.LENGTH_SHORT).show();
                    return;
                }
                Regels r = Regels.van(c);
                r.pin = maak(een);
                r.bewaar();
                openTot = SystemClock.elapsedRealtime() + BLIJFT_OPEN;
                klaar.run();
            });
        });
    }

    private static void invoer(Context c, String titel, boolean overlay, Consumer<String> klaar) {
        EditText e = new EditText(c);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setGravity(Gravity.CENTER);
        e.setTextSize(24);
        e.setTextColor(c.getColor(R.color.tekst));
        FrameLayout f = new FrameLayout(c);
        f.setPadding(Ui.dp(c, 24), Ui.dp(c, 8), Ui.dp(c, 24), 0);
        f.addView(e);
        AlertDialog d = new AlertDialog.Builder(c).setTitle(titel).setView(f)
                .setPositiveButton("OK", (x, w) -> klaar.accept(e.getText().toString()))
                .setNegativeButton("Annuleren", null).create();
        if (overlay) d.getWindow().setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        e.requestFocus();
    }

    static String maak(String code) {
        byte[] z = new byte[8];
        new SecureRandom().nextBytes(z);
        String zout = hex(z);
        return zout + ":" + hash(zout, code);
    }

    static boolean klopt(String bewaard, String code) {
        String[] d = bewaard.split(":");
        return d.length == 2 && d[1].equals(hash(d[0], code));
    }

    private static String hash(String zout, String code) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest((zout + code).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format(java.util.Locale.ROOT, "%02x", x));
        return s.toString();
    }
}
