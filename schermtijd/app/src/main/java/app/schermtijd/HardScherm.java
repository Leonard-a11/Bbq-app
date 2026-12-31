package app.schermtijd;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.os.Build;
import android.telecom.TelecomManager;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Hardcore: een scherm over de hele telefoon tot de time-out voorbij is.
 * Bellen kan altijd en er is altijd een (dure) noodstop.
 */
class HardScherm {
    static final long NOODSTOP_WACHT = 30_000;
    /** Zo lang mag je na "Bellen" zelf de telefoon-app zoeken, voor het geval het toestel het openen tegenhoudt. */
    private static final long BEL_TIJD = 20_000;

    private final Context c;
    private View scherm;
    private TextView rest, stop;
    private Ui.Balk balk;
    private long belTot, noodVan;

    HardScherm(Context c) { this.c = c; }

    boolean zichtbaar() { return scherm != null; }

    void weg() {
        if (scherm == null) return;
        c.getSystemService(WindowManager.class).removeViewImmediate(scherm);
        scherm = null;
        noodVan = 0;
    }

    /** Elke seconde aangeroepen zolang hardcore loopt. */
    void bijwerken(Grill.Kook k, Set<String> open, long nu) {
        if (!Toegang.overlay(c) || gaOpzij(open, nu)) {
            weg();
            return;
        }
        if (scherm == null) toon(k);
        teksten(k, nu);
        // Wat eronder open staat zou doortellen als schermtijd.
        for (String a : open) if (!a.equals(Meter.thuis())) {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            break;
        }
    }

    /** Tijdens een gesprek en in de telefoon-app is het scherm vrij. */
    private boolean gaOpzij(Set<String> open, long nu) {
        // Ook gesprekken via bijvoorbeeld WhatsApp; hiervoor is geen toestemming nodig.
        if (c.getSystemService(AudioManager.class).getMode() != AudioManager.MODE_NORMAL) return true;
        Set<String> bellen = new HashSet<>(Arrays.asList("com.android.incallui", "com.android.server.telecom", "com.android.phone",
                "com.android.emergency", "com.google.android.apps.safetyhub", "com.android.contacts", "com.google.android.contacts"));
        bellen.add(c.getSystemService(TelecomManager.class).getDefaultDialerPackage());
        boolean gevonden = false, anders = false;
        for (String a : open) {
            if (bellen.contains(a)) gevonden = true;
            else if (!a.equals(Meter.thuis()) && !(a.equals(c.getPackageName()) && nu < belTot)) anders = true;
        }
        return !anders && (gevonden || nu < belTot);
    }

    private void toon(Grill.Kook k) {
        View v = maak(k);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE);
        p.screenOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (Build.VERSION.SDK_INT >= 30) p.setFitInsetsTypes(0);
        c.getSystemService(WindowManager.class).addView(v, p);
        scherm = v;
    }

    @SuppressLint("ViewConstructor")
    private static class Vast extends ScrollView {
        Vast(Context c) { super(c); }

        @Override
        public boolean dispatchKeyEvent(KeyEvent e) {
            return e.getKeyCode() == KeyEvent.KEYCODE_BACK || super.dispatchKeyEvent(e);
        }
    }

    private static void midden(LinearLayout l, View v, int boven) {
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        l.addView(v, Ui.breed(l.getContext(), boven));
    }

    private View maak(Grill.Kook k) {
        Context t = new ContextThemeWrapper(c, R.style.Thema);
        LinearLayout l = new LinearLayout(t);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(Ui.dp(t, 32), Ui.dp(t, 56), Ui.dp(t, 32), Ui.dp(t, 56));

        Grill.Gerecht g = k.gerecht();
        GrillView grill = new GrillView(t);
        grill.zet(g == null ? "🍢" : g.teken, true);
        grill.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        l.addView(grill, new LinearLayout.LayoutParams(-1, Ui.dp(t, 184)));
        midden(l, Ui.tekst(t, "Hardcore", 16, R.color.vuur, true), 20);
        rest = Ui.tekst(t, "", 40, R.color.tekst, false);
        midden(l, rest, 4);
        midden(l, Ui.tekst(t, "Je telefoon gaat open om " + Tijd.klok(k.eind, ZoneId.systemDefault()) + ". Leg hem weg.", 16, R.color.zacht, false), 4);
        balk = new Ui.Balk(t);
        LinearLayout.LayoutParams p = Ui.breed(t, 20);
        p.height = Ui.dp(t, 8);
        l.addView(balk, p);
        midden(l, Ui.tekst(t, "Volhouden: +" + k.waarde() * Grill.factor(Regels.van(c).grill.hitte) + " kolen", 15, R.color.tekst, true), 14);

        l.addView(Ui.knop(t, "Bellen (ook 112)", true, x -> {
            belTot = Tijd.nu() + BEL_TIJD;
            c.startActivity(new Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            weg();
        }), Ui.breed(t, 32));
        stop = Ui.knop(t, "", false, x -> stoppen(t));
        l.addView(stop, Ui.breed(t, 12));

        ScrollView s = new Vast(t);
        s.setFillViewport(true);
        s.setBackgroundColor(t.getColor(R.color.grond));
        s.addView(l);
        return s;
    }

    private void stoppen(Context t) {
        Regels r = Regels.van(c);
        long nu = Tijd.nu();
        Grill.Kook k = r.hardcore(nu);
        if (k == null || k.gratisStoppen(nu)) klaar(r);
        else if (noodVan == 0) {
            noodVan = nu;
            teksten(k, nu);
        } else if (nu - noodVan >= NOODSTOP_WACHT) Slot.vraag(t, true, () -> klaar(r));
    }

    private void klaar(Regels r) {
        r.stopHardcore();
        weg();
    }

    private void teksten(Grill.Kook k, long nu) {
        zet(rest, Tijd.over(k.eind - nu));
        balk.zet((nu - k.start) / (float) (k.eind - k.start), R.color.vuur);
        long wacht = NOODSTOP_WACHT - (nu - noodVan);
        zet(stop, k.gratisStoppen(nu) ? "Toch niet (nu nog gratis)"
                : noodVan == 0 ? "Noodstop (−" + k.boete() + " kolen)"
                : wacht > 0 ? "Denk er nog even over na: " + Tijd.over(wacht) : "Ja, stop en verlies " + k.boete() + " kolen");
    }

    private static void zet(TextView v, String s) { if (!s.contentEquals(v.getText())) v.setText(s); }
}
