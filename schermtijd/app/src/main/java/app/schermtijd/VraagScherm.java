package app.schermtijd;

import android.content.Context;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Korte vraag bij het openen van een app uit het programma: waarom? En daarna de afspraak met jezelf. */
class VraagScherm {
    /** Zo lang moet je wachten voor je toch door mag. */
    static final int WACHT_SEC = 5;

    private final Context c;
    private View scherm;
    private LinearLayout l;
    private String app;

    VraagScherm(Context c) { this.c = c; }

    boolean zichtbaar() { return scherm != null; }

    String app() { return app; }

    void weg() {
        if (scherm == null) return;
        c.getSystemService(WindowManager.class).removeViewImmediate(scherm);
        scherm = null;
        app = null;
    }

    void toon(String id) {
        if (!Toegang.overlay(c)) return;
        Context t = new ContextThemeWrapper(c, R.style.Thema);
        l = new LinearLayout(t);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(Ui.dp(t, 32), Ui.dp(t, 48), Ui.dp(t, 32), Ui.dp(t, 48));
        ScrollView s = new ScrollView(t) {
            @Override
            public boolean dispatchKeyEvent(KeyEvent e) {
                if (e.getKeyCode() != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e);
                if (e.getAction() == KeyEvent.ACTION_UP) laatMaar();
                return true;
            }
        };
        s.setFillViewport(true);
        s.setBackgroundColor(t.getColor(R.color.grond));
        s.addView(l);
        app = id;
        vraag(t);
        c.getSystemService(WindowManager.class).addView(s, new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE));
        scherm = s;
    }

    private void midden(View v, int boven) {
        v.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        l.addView(v, Ui.breed(l.getContext(), boven));
    }

    private void vraag(Context t) {
        ImageView i = new ImageView(t);
        i.setImageDrawable(Apps.icoon(c, app));
        l.addView(i, new LinearLayout.LayoutParams(Ui.dp(t, 72), Ui.dp(t, 72)));
        midden(Ui.tekst(t, "Waarom open je " + Apps.naam(c, app) + "?", 28, R.color.tekst, false), 24);
        Plan p = Regels.van(c).plan;
        long ms = p.groep.gebruikt(Meter.vandaag());
        midden(Ui.tekst(t, "Vandaag " + Tijd.duur(ms) + (p.limiet() < 0 ? "" : " van " + Plan.tijd(p.limiet())), 16, R.color.zacht, false), 8);
        for (int n = 0; n < Plan.REDEN.length; n++) {
            int reden = n;
            l.addView(Ui.knop(t, Plan.REDEN[n], false, v -> {
                p.antwoord(reden, Tijd.nu());
                Regels.van(c).bewaar();
                // In de meetweek alleen kijken; voor iets nodigs hoef je niet na te denken.
                if (reden == Plan.NODIG || p.stap == 0) weg();
                else afspraak(t, p);
            }), Ui.breed(t, n == 0 ? 28 : 8));
        }
        l.addView(Ui.knop(t, "Laat maar", true, v -> laatMaar()), Ui.breed(t, 24));
    }

    private void afspraak(Context t, Plan p) {
        l.removeAllViews();
        midden(Ui.tekst(t, "Je sprak met jezelf af", 16, R.color.zacht, false), 0);
        midden(Ui.tekst(t, p.afspraak(), 26, R.color.tekst, false), 12);
        l.addView(Ui.knop(t, "Doe ik", true, v -> laatMaar()), Ui.breed(t, 36));
        TextView toch = Ui.knop(t, "", false, v -> weg());
        l.addView(toch, Ui.breed(t, 12));
        tel(toch, WACHT_SEC);
    }

    private void tel(TextView toch, int sec) {
        toch.setEnabled(sec == 0);
        toch.setAlpha(sec == 0 ? 1 : .5f);
        toch.setText(sec == 0 ? "Toch openen" : "Toch openen over " + sec);
        if (sec > 0) toch.postDelayed(() -> tel(toch, sec - 1), 1000);
    }

    private void laatMaar() {
        Regels r = Regels.van(c);
        r.plan.laatMaar(app);
        r.bewaar();
        c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        weg();
    }
}
