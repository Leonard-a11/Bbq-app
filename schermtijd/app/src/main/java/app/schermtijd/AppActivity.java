package app.schermtijd;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Eén app: tijd over, gebruik per dag, limiet en bloktijden. */
public class AppActivity extends Activity {
    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Runnable tik = new Runnable() {
        @Override public void run() { ververs(); klok.postDelayed(this, 1000); }
    };
    private String app;
    private TextView groot, uitleg, pauze;
    private Ui.Balk balk;
    private Ui.Week week;
    private LinearLayout regels;

    static Intent voor(Context c, String app) { return new Intent(c, AppActivity.class).putExtra("app", app); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        app = getIntent().getStringExtra("app");
        LinearLayout l = Ui.scherm(this, Apps.naam(this, app));

        LinearLayout k = Ui.kaart(this);
        LinearLayout rij = Ui.rij(this);
        ImageView i = new ImageView(this);
        i.setImageDrawable(Apps.icoon(this, app));
        rij.addView(i, new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52)));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 16), 0, 0, 0);
        groot = Ui.tekst(this, "", 26, R.color.tekst, true);
        uitleg = Ui.tekst(this, "", 14, R.color.zacht, false);
        t.addView(groot);
        t.addView(uitleg);
        rij.addView(t, Ui.rest());
        k.addView(rij);
        balk = new Ui.Balk(this);
        LinearLayout.LayoutParams p = Ui.breed(this, 14);
        p.height = Ui.dp(this, 8);
        k.addView(balk, p);
        l.addView(k, Ui.breed(this, 8));
        pauze = Ui.knop(this, "", false, v -> {
            Regels r = Regels.van(this);
            if (r.heeftPauze(app, Tijd.nu())) { r.zetPauze(app, 0); ververs(); }
            else Ui.vraagTimeout(this, Apps.naam(this, app), tot -> { r.zetPauze(app, tot); ververs(); });
        });
        l.addView(pauze, Ui.breed(this, 8));

        regels = new LinearLayout(this);
        regels.setOrientation(LinearLayout.VERTICAL);
        l.addView(regels);

        kop(l, "Afgelopen 7 dagen");
        LinearLayout wk = Ui.kaart(this);
        week = new Ui.Week(this);
        wk.addView(week, new LinearLayout.LayoutParams(-1, Ui.dp(this, 150)));
        l.addView(wk, Ui.breed(this, 8));
    }

    private void kop(LinearLayout l, String s) { l.addView(Ui.tekst(this, s, 16, R.color.tekst, true), Ui.breed(this, 24)); }

    @Override
    protected void onResume() {
        super.onResume();
        toonRegels();
        tik.run();
        if (Toegang.gebruik(this)) {
            Context c = getApplicationContext();
            new Thread(() -> {
                List<Map<String, Long>> d = Meter.week(c);
                klok.post(() -> toonWeek(d));
            }).start();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        klok.removeCallbacks(tik);
    }

    void toonWeek(List<Map<String, Long>> d) {
        long[] ms = new long[d.size()];
        String[] dag = new String[d.size()];
        LocalDate nu = Tijd.vandaag();
        for (int i = 0; i < ms.length; i++) {
            ms[i] = d.get(i).getOrDefault(app, 0L);
            dag[i] = Blok.DAG[nu.minusDays(ms.length - 1 - i).getDayOfWeek().getValue() - 1];
        }
        week.zet(ms, dag);
    }

    private void ververs() {
        if (Toegang.gebruik(this)) Meter.bijwerken(this);
        ZoneId z = ZoneId.systemDefault();
        Regels.Status s = Regels.van(this).status(app, Meter.vandaag().getOrDefault(app, 0L), Tijd.nu(), z);
        String st = Tijd.stand(s, z);
        groot.setText(st.isEmpty() ? Tijd.duur(s.gebruikt) + " vandaag" : s.limietOp() && s.geblokkeerd && s.dichtTot() == 0 ? s.limiet == 0 ? "Vandaag dicht" : "Tijd is op"
                : st.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + st.substring(1));
        groot.setTextColor(getColor(st.isEmpty() ? R.color.tekst : Ui.kleur(s)));
        String u = s.limiet > 0 ? Tijd.duur(s.gebruikt) + " van " + Tijd.duur(s.limiet) + " gebruikt"
                : st.isEmpty() ? "Geen limiet vandaag" : Tijd.duur(s.gebruikt) + " vandaag";
        if (s.geblokkeerd && s.pauzeTot > 0) u += s.pauzeVan == null ? " · time-out" : " · " + s.pauzeVan;
        pauze.setText(Regels.van(this).heeftPauze(app, Tijd.nu()) ? "Time-out stoppen" : "Time-out geven");
        if (s.extra) u += " · extra tijd";
        uitleg.setText(u);
        balk.setVisibility(s.limiet > 0 ? View.VISIBLE : View.GONE);
        if (s.limiet > 0) balk.zet(s.geblokkeerd ? 0 : 1 - s.gebruikt / (float) s.limiet, Ui.kleur(s));
    }

    private void toonRegels() {
        regels.removeAllViews();
        Regels r = Regels.van(this);
        int[] l = r.limieten.getOrDefault(app, new int[]{-1, -1});
        kop(regels, "Limiet per dag");
        LinearLayout k = Ui.kaart(this);
        limietRij(k, "Maandag t/m vrijdag", l[0], m -> r.zetLimiet(app, m, l[1]));
        limietRij(k, "Zaterdag en zondag", l[1], m -> r.zetLimiet(app, l[0], m));
        regels.addView(k, Ui.breed(this, 8));

        kop(regels, "Bloktijden");
        k = Ui.kaart(this);
        if (r.blokken.isEmpty()) k.addView(Ui.tekst(this, "Je hebt nog geen bloktijden.", 15, R.color.zacht, false));
        for (Blok b : r.blokken) {
            Switch s = new Switch(this);
            s.setText(b.naam + "\n" + b.tijden() + ", " + b.dagTekst() + (b.aan ? "" : " (staat uit)"));
            s.setTextSize(15);
            s.setTextColor(getColor(R.color.tekst));
            s.setMinHeight(Ui.dp(this, 56));
            s.setChecked(b.apps.contains(app));
            s.setOnCheckedChangeListener((v, aan) -> {
                if (aan) b.apps.add(app); else b.apps.remove(app);
                r.bewaar();
                ververs();
            });
            k.addView(s, Ui.breed(this, 0));
        }
        k.addView(Ui.knop(this, "Nieuwe bloktijd voor deze app", false,
                v -> startActivity(new Intent(this, BlokActivity.class).putExtra("app", app))), Ui.breed(this, 12));
        regels.addView(k, Ui.breed(this, 8));
    }

    private interface Kies { void minuten(int m); }

    private void limietRij(LinearLayout k, String dagen, int nu, Kies kies) {
        LinearLayout rij = Ui.rij(this);
        rij.setMinimumHeight(Ui.dp(this, 52));
        rij.setBackground(Ui.tikbaar(this, Ui.vlak(this, R.color.kaart, 8)));
        rij.addView(Ui.tekst(this, dagen, 16, R.color.tekst, false), Ui.rest());
        rij.addView(Ui.tekst(this, Tijd.limiet(nu), 16, R.color.accent, true));
        rij.setAccessibilityDelegate(Ui.alsKnop());
        rij.setOnClickListener(v -> vraagLimiet(dagen, nu, kies));
        k.addView(rij);
    }

    private void vraagLimiet(String dagen, int nu, Kies kies) {
        Ui.vraagDuur(this, dagen, "Bij 0 uur en 0 min is de app de hele dag dicht.", nu < 0 ? 60 : nu, "Bewaren", "Geen limiet",
                m -> { kies.minuten(m); toonRegels(); ververs(); });
    }
}
