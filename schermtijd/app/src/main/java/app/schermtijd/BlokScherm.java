package app.schermtijd;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.net.Uri;
import android.provider.Browser;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;

import java.time.LocalDate;
import java.time.ZoneId;

/** Sluit de app (naar het startscherm) en legt er een scherm overheen dat uitlegt waarom. */
class BlokScherm {
    private static final String[] IDEE = {"loop even een rondje buiten", "drink een glas water", "bel iemand die je lang niet sprak",
            "lees een paar bladzijden", "zet een muziekje op", "ruim één ding op", "rek je even uit"};

    private final Context c;
    private View scherm;
    private String host;
    private String app;
    /** De browser als het om een website gaat, anders null. */
    private String browser;

    BlokScherm(Context c) { this.c = c; }

    boolean zichtbaar() { return scherm != null; }

    String app() { return app; }

    String browser() { return browser; }

    void weg() {
        if (scherm == null) return;
        c.getSystemService(WindowManager.class).removeViewImmediate(scherm);
        scherm = null;
        app = null;
        browser = null;
    }

    /** Een website: de browser gaat naar een neutrale pagina, anders sta je na Oké weer op dezelfde site. */
    void toonSite(String id, Regels.Status s, String browser, String host) {
        this.browser = browser;
        this.host = host;
        toon(id, s);
    }

    private void sluit() {
        if (browser != null && Web.id(c, Web.VEILIG) == null) try {
            naarSite(Web.VEILIG);
            return;
        } catch (ActivityNotFoundException e) {
            // dan maar naar het startscherm
        }
        c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    private void naarSite(String adres) {
        // Met dit kenmerk hergebruiken browsers één tabblad in plaats van steeds een nieuw te openen.
        c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://" + adres)).setPackage(browser)
                .putExtra(Browser.EXTRA_APPLICATION_ID, c.getPackageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    void toon(String id, Regels.Status s) {
        if (!Toegang.overlay(c)) return;
        View v = maak(id, s);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE);
        c.getSystemService(WindowManager.class).addView(v, p);
        scherm = v;
        app = id;
        sluit();
    }

    View maak(String id, Regels.Status s) {
        Context t = new ContextThemeWrapper(c, R.style.Thema);
        ZoneId z = ZoneId.systemDefault();
        String naam = Apps.naam(c, id);
        LinearLayout l = new LinearLayout(t) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    if (e.getAction() == KeyEvent.ACTION_UP) weg();
                    return true;
                }
                return super.dispatchKeyEvent(e);
            }
        };
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(t.getColor(R.color.grond));
        l.setPadding(Ui.dp(t, 32), Ui.dp(t, 48), Ui.dp(t, 32), Ui.dp(t, 48));

        ImageView i = new ImageView(t);
        i.setImageDrawable(Apps.icoon(c, id));
        l.addView(i, new LinearLayout.LayoutParams(Ui.dp(t, 72), Ui.dp(t, 72)));

        String kop = s.pauzeTot == Groep.TOT_AAN ? naam + " staat uit"
                : s.dichtTot() > 0 ? naam + " is dicht tot " + Tijd.klok(s.dichtTot(), z)
                : s.limiet == 0 ? naam + " is vandaag dicht" : "Je tijd voor " + (s.limietVan == null ? naam : s.limietVan) + " is op";
        String uitleg = s.pauzeTot == Groep.TOT_AAN ? "Je hebt " + s.pauzeVan + " uitgezet. Weer aanzetten kan in Schermtijd."
                : s.pauzeTot > s.blokTot ? (s.pauzeVan == null ? "Time-out" : "Time-out voor " + s.pauzeVan)
                : s.blok != null ? s.blok.naam + ", " + s.blok.tijden()
                : s.limiet == 0 ? "Zo heb je het ingesteld."
                : "Vandaag " + Tijd.duur(s.limietGebruikt) + " gebruikt van " + Tijd.duur(s.limiet) + ". Morgen kun je weer.";
        View k = Ui.tekst(t, kop, 28, R.color.tekst, false);
        k.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        l.addView(k, Ui.breed(t, 24));
        View u = Ui.tekst(t, uitleg, 16, R.color.zacht, false);
        u.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        l.addView(u, Ui.breed(t, 8));

        Grill.Kook kook = Regels.van(c).kookVan(id, Tijd.nu());
        Grill.Gerecht ger = kook == null ? null : kook.gerecht();
        View idee = Ui.tekst(t, ger != null ? ger.teken + " " + ger.naam + " op het vuur, nog " + Tijd.over(kook.eind - Tijd.nu())
                : "Idee: " + IDEE[(int) (Tijd.nu() / 60_000 % IDEE.length)], 16, R.color.tekst, false);
        idee.setBackground(Ui.vlak(t, R.color.kaart, 24));
        idee.setPadding(Ui.dp(t, 16), Ui.dp(t, 14), Ui.dp(t, 16), Ui.dp(t, 14));
        idee.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        l.addView(idee, Ui.breed(t, 28));

        l.addView(Ui.knop(t, "Oké", true, x -> weg()), Ui.breed(t, 40));
        int nog = Regels.van(c).extraOver(id, Tijd.vandaag());
        if (nog > 0 && !s.streng) l.addView(Ui.knop(t, "Nog " + Regels.van(c).extraMin + " minuten (−" + Regels.van(c).prijsExtra(id, Tijd.nu()) + " kolen, kan nog " + nog + "×)", false, x -> Slot.vraag(t, true, () -> {
            Regels.van(c).geefExtra(id, Tijd.nu(), Tijd.vandaag());
            if (browser != null) {
                try {
                    naarSite(host);
                } catch (ActivityNotFoundException e) {
                    // browser net verwijderd
                }
                weg();
                return;
            }
            weg();
            Intent terug = c.getPackageManager().getLaunchIntentForPackage(id);
            if (terug != null) c.startActivity(terug.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        })), Ui.breed(t, 12));
        return l;
    }
}
