package app.schermtijd;

import android.app.Activity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Tabblad met het gebruik van de afgelopen week. */
class Inzicht {
    private final Activity a;
    private final LinearLayout kolom;
    private Teller week;
    private int gekozen = 6;

    Inzicht(Activity a, LinearLayout kolom) {
        this.a = a;
        this.kolom = kolom;
    }

    void zet(Teller week) {
        this.week = week;
        toon();
    }

    private long totaal(int dag) {
        long t = 0;
        for (Apps.App x : Apps.lijst) t += week.dagen.get(dag).getOrDefault(x.id, 0L);
        return t;
    }

    /** Gemiddelde van de dagen vóór vandaag waarvan gegevens zijn; -1 = nog geen. */
    static long gemiddeld(long[] ms) {
        long som = 0;
        int n = 0;
        for (int i = 0; i < ms.length - 1; i++) if (ms[i] > 0) { som += ms[i]; n++; }
        return n == 0 ? -1 : som / n;
    }

    private void toon() {
        kolom.removeAllViews();
        if (week == null || Apps.lijst.isEmpty()) return;
        LocalDate nu = Tijd.vandaag();
        long[] ms = new long[7];
        String[] dag = new String[7];
        for (int i = 0; i < 7; i++) {
            ms[i] = totaal(i);
            dag[i] = Blok.DAG[nu.minusDays(6 - i).getDayOfWeek().getValue() - 1];
        }
        long gem = gemiddeld(ms);

        LinearLayout k = Ui.kaart(a);
        k.addView(Ui.tekst(a, "Afgelopen 7 dagen", 14, R.color.zacht, false));
        k.addView(Ui.tekst(a, gem < 0 ? "Nog geen eerdere dagen" : "Gemiddeld " + Tijd.duur(gem) + " per dag", 20, R.color.tekst, true));
        Ui.Week w = new Ui.Week(a);
        w.zet(ms, dag, gekozen, i -> { gekozen = i; toon(); });
        LinearLayout.LayoutParams p = Ui.breed(a, 12);
        p.height = Ui.dp(a, 170);
        k.addView(w, p);
        k.addView(Ui.tekst(a, "Tik op een dag voor de details.", 13, R.color.zacht, false), Ui.breed(a, 6));
        kolom.addView(k, Ui.breed(a, 12));

        int reeks = Regels.van(a).reeks(nu);
        LinearLayout r = Ui.kaart(a);
        r.addView(Ui.tekst(a, reeks == 0 ? "Begin vandaag je reeks" : reeks + (reeks == 1 ? " dag" : " dagen") + " op rij", 20, R.color.tekst, true));
        r.addView(Ui.tekst(a, reeks == 0 ? "Elke dag zonder extra tijd telt mee." : "zonder extra tijd te nemen", 14, R.color.zacht, false));
        kolom.addView(r, Ui.breed(a, 8));

        String welke = gekozen == 6 ? "Vandaag" : gekozen == 5 ? "Gisteren" : Blok.DAGEN[nu.minusDays(6 - gekozen).getDayOfWeek().getValue() - 1];
        LinearLayout cijfers = Ui.rij(a);
        cijfers.addView(cijfer(Tijd.duur(ms[gekozen]), "schermtijd"), Ui.rest());
        cijfers.addView(cijfer(week.ontgrendeldPerDag.get(gekozen) + "×", "ontgrendeld"), Ui.rest());
        LinearLayout d = Ui.kaart(a);
        d.addView(Ui.tekst(a, welke, 16, R.color.tekst, true));
        d.addView(cijfers, Ui.breed(a, 10));

        List<Apps.App> top = new ArrayList<>();
        for (Apps.App x : Apps.lijst) if (tijd(x) >= 60_000) top.add(x);
        top.sort((x, y) -> Long.compare(tijd(y), tijd(x)));
        for (int i = 0; i < Math.min(10, top.size()); i++) d.addView(rij(top.get(i), tijd(top.get(0))), Ui.breed(a, 16));
        if (top.isEmpty()) d.addView(Ui.tekst(a, "Geen gebruik gemeten.", 14, R.color.zacht, false), Ui.breed(a, 12));
        kolom.addView(d, Ui.breed(a, 8));
    }

    private long tijd(Apps.App x) { return week.dagen.get(gekozen).getOrDefault(x.id, 0L); }

    private View cijfer(String groot, String klein) {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.addView(Ui.tekst(a, groot, 24, R.color.tekst, true));
        l.addView(Ui.tekst(a, klein, 14, R.color.zacht, false));
        return l;
    }

    private View rij(Apps.App x, long max) {
        LinearLayout l = Ui.rij(a);
        ImageView i = new ImageView(a);
        i.setImageDrawable(x.icoon);
        l.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32)));
        LinearLayout m = new LinearLayout(a);
        m.setOrientation(LinearLayout.VERTICAL);
        m.setPadding(Ui.dp(a, 12), 0, 0, 0);
        LinearLayout t = Ui.rij(a);
        TextView n = Ui.tekst(a, x.naam, 15, R.color.tekst, false);
        n.setSingleLine();
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(n, Ui.rest());
        // 0 keer kan: dan stond de app om middernacht al open.
        int keer = week.kerenPerDag.get(gekozen).getOrDefault(x.id, 0);
        t.addView(Ui.tekst(a, (keer > 0 ? keer + "× · " : "") + Tijd.duur(tijd(x)), 14, R.color.zacht, false));
        m.addView(t);
        Ui.Balk b = new Ui.Balk(a);
        b.zet(tijd(x) / (float) max, R.color.accent);
        LinearLayout.LayoutParams p = Ui.breed(a, 6);
        p.height = Ui.dp(a, 5);
        m.addView(b, p);
        l.addView(m, Ui.rest());
        l.setOnClickListener(v -> a.startActivity(AppActivity.voor(a, x.id)));
        return l;
    }
}
