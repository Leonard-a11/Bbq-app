package app.schermtijd;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Programma starten en volgen. */
public class PlanActivity extends Activity {
    private static final int[] DOEL = {15, 30, 45, 60, 90, 120};
    private final Handler klok = new Handler(Looper.getMainLooper());
    private final Set<String> apps = new TreeSet<>();
    private int doel = 30;
    private boolean doelGekozen, traag = true;
    private LinearLayout l, doelen;
    private TextView nu;
    private Teller week;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) {
            apps.addAll(b.getStringArrayList("apps"));
            doel = b.getInt("doel");
            doelGekozen = b.getBoolean("doelGekozen");
            traag = b.getBoolean("traag");
        }
        boolean nieuw = b == null;
        Runnable klaar = () -> { if (nieuw) kiesApps(); toon(); };
        if (Apps.lijst.isEmpty()) Apps.laad(this, klaar);
        else klaar.run();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putStringArrayList("apps", new ArrayList<>(apps));
        b.putInt("doel", doel);
        b.putBoolean("doelGekozen", doelGekozen);
        b.putBoolean("traag", traag);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (l != null && Regels.van(this).plan.actief) toon();
        if (!Toegang.gebruik(this)) return;
        android.content.Context c = getApplicationContext();
        new Thread(() -> {
            Teller t = Meter.week(c);
            klok.post(() -> { week = t; toonNu(); });
        }).start();
    }

    private void kiesApps() {
        for (Apps.App a : Apps.lijst) if (GroepActivity.SOCIALS.contains(a.id)) apps.add(a.id);
    }

    private void toon() {
        if (Toegang.gebruik(this)) Meter.bijwerken(this);
        l = Ui.scherm(this, "Mijn programma");
        if (Regels.van(this).plan.actief) volgen();
        else beginnen();
    }

    private void kop(String s) { l.addView(Ui.tekst(this, s, 16, R.color.tekst, true), Ui.breed(this, 24)); }

    private TextView zacht(LinearLayout k, String s, int boven) {
        TextView t = Ui.tekst(this, s, 14, R.color.zacht, false);
        k.addView(t, Ui.breed(this, boven));
        return t;
    }

    private LinearLayout kaart() {
        LinearLayout k = Ui.kaart(this);
        l.addView(k, Ui.breed(this, 8));
        return k;
    }

    // --- starten ---

    private void beginnen() {
        Plan p = Regels.van(this).plan;
        LinearLayout k = kaart();
        k.addView(Ui.tekst(this, "In kleine stappen naar minder", 18, R.color.tekst, true));
        zacht(k, "Week 1 blokkeert niets. De app vraagt alleen waarom je iets opent. Daarna zakt je limiet elke week een beetje, tot je doel. "
                + "Lukt een week niet, dan blijft hij gewoon staan. Na een week of 8 ben je er.", 4);

        kop("Hoeveel wil je straks per dag?");
        k = kaart();
        nu = zacht(k, "", 0);
        doelen = new LinearLayout(this);
        doelen.setOrientation(LinearLayout.VERTICAL);
        k.addView(doelen, Ui.breed(this, 12));
        toonNu();

        kop("Wat ga je in plaats daarvan doen?");
        EditText als = Ui.invoer(this, "ik me verveel", p.als), dan = Ui.invoer(this, "pak ik een boek", p.dan);
        zacht(l, "Als …", 8).setPadding(Ui.dp(this, 16), 0, 0, 0);
        l.addView(als, Ui.breed(this, 4));
        zacht(l, "dan …", 8).setPadding(Ui.dp(this, 16), 0, 0, 0);
        l.addView(dan, Ui.breed(this, 4));
        als.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        dan.setInputType(android.text.InputType.TYPE_CLASS_TEXT);

        kop("Bescherm jezelf tegen zwakke momenten");
        k = kaart();
        android.widget.Switch s = Ui.schakelaar(this, traag, aan -> traag = aan);
        s.setText("Versoepelen gaat pas morgenochtend in");
        s.setTextSize(16);
        s.setTextColor(getColor(R.color.tekst));
        s.setMinHeight(Ui.dp(this, 52));
        k.addView(s);
        zacht(k, "Een limiet verhogen of een bloktijd uitzetten werkt dan pas de volgende ochtend. Strenger maken kan altijd meteen.", 4);

        kop("Voor deze apps");
        Ui.vinkjes(this, kaart(), apps);

        Ui.onderknop(l, "Programma starten", v -> {
            if (apps.isEmpty()) {
                Toast.makeText(this, "Kies minstens één app", Toast.LENGTH_SHORT).show();
                return;
            }
            String a = tekst(als, "ik me verveel"), d = tekst(dan, "loop ik een rondje");
            Regels r = Regels.van(this);
            r.plan.start(apps, doel, a, d, Tijd.vandaag());
            r.morgen.remove("plan");
            r.traag |= traag;
            r.bewaar();
            WaakService.start(this);
            toon();
        });
    }

    private static String tekst(EditText e, String anders) {
        String s = e.getText().toString().trim();
        while (s.endsWith(".")) s = s.substring(0, s.length() - 1);
        return s.isEmpty() ? anders : s;
    }

    /** Huidig gemiddelde erbij en een doel voorstellen: ongeveer de helft. */
    private void toonNu() {
        if (nu == null || Regels.van(this).plan.actief) return;
        long som = 0;
        int n = 0;
        if (week != null) for (int i = 0; i < 6; i++) {
            Map<String, Long> d = week.dagen.get(i);
            if (d.isEmpty()) continue;
            n++;
            for (String a : apps) som += d.getOrDefault(a, 0L);
        }
        int gem = n == 0 ? 0 : (int) (som / n / 60_000);
        nu.setText(gem == 0 ? "Je kunt dit later nog aanpassen." : "Je zit nu op gemiddeld " + Plan.tijd(gem) + " per dag.");
        if (!doelGekozen && gem > 0) {
            doel = DOEL[0];
            for (int d : DOEL) if (d <= gem / 2) doel = d;
        }
        toonDoelen();
    }

    private void toonDoelen() {
        doelen.removeAllViews();
        String[] naam = new String[DOEL.length];
        int gekozen = -1;
        for (int i = 0; i < DOEL.length; i++) {
            naam[i] = Plan.tijd(DOEL[i]);
            if (DOEL[i] == doel) gekozen = i;
        }
        Ui.raster(doelen, naam, gekozen, i -> {
            doel = DOEL[i];
            doelGekozen = true;
            toonDoelen();
        });
    }

    // --- volgen ---

    private void volgen() {
        Regels r = Regels.van(this);
        Plan p = r.plan;
        LocalDate vandaag = Tijd.vandaag();
        if (p.stap == Plan.KLAAR) {
            klaar(r, p);
            return;
        }
        if (p.terugblik) terugblik(r, p);

        LinearLayout k = kaart();
        zacht(k, "Week " + p.weekNummer() + ", dag " + p.dagVanWeek(vandaag), 0);
        int lim = p.limiet();
        long ms = p.groep.gebruikt(Meter.vandaag());
        k.addView(Ui.tekst(this, lim < 0 ? "Alleen kijken" : Tijd.duur(ms) + " van " + Plan.tijd(lim), 24, R.color.tekst, true), Ui.breed(this, 2));
        if (lim > 0) {
            Ui.Balk b = new Ui.Balk(this);
            float over = 1 - ms / (lim * 60_000f);
            b.zet(over, over <= 0 ? R.color.rood : over < .2f ? R.color.let_op : R.color.accent);
            LinearLayout.LayoutParams bp = Ui.breed(this, 12);
            bp.height = Ui.dp(this, 8);
            k.addView(b, bp);
        }
        zacht(k, lim < 0 ? "Vandaag " + Tijd.duur(ms) + ". Gebruik je telefoon zoals altijd en geef eerlijk antwoord als de app vraagt waarom."
                : "Stap " + p.stap + " van " + Plan.STAPPEN + ". " + (p.stap == Plan.STAPPEN ? "Dit is je doel. Nog één goede week."
                : "Lukt het minstens 4 van de 7 dagen, dan wordt het " + Plan.tijd(p.limiet(p.stap + 1)) + "."), 10);
        if (p.afbouwen()) zacht(k, "Je bent aan het afbouwen: de app vraagt nog maar één keer per dag waarom, en extra tijd kost geen kolen meer.", 8);

        if (p.gewonnen() > 0) {
            k = kaart();
            zacht(k, "Teruggewonnen", 0);
            k.addView(Ui.tekst(this, Plan.tijd(p.gewonnen()), 32, R.color.accent, true));
            zacht(k, "Vergeleken met je meetweek van " + Plan.tijd(p.begin) + " per dag.", 0);
        }
        grafiek(p);

        kop("Waarom je opent, deze week");
        k = kaart();
        int max = 1, totaal = 0;
        for (int i = 0; i < Plan.REDEN.length; i++) { max = Math.max(max, p.aantal(i)); totaal += p.aantal(i); }
        if (totaal == 0) zacht(k, "Nog niets. De vraag komt als je een van je gekozen apps opent.", 0);
        else for (int i = 0; i < Plan.REDEN.length; i++) {
            LinearLayout rij = Ui.rij(this);
            rij.addView(Ui.tekst(this, Plan.REDEN[i], 15, R.color.tekst, false), Ui.rest());
            rij.addView(Ui.tekst(this, p.aantal(i) + "×", 14, R.color.zacht, false));
            k.addView(rij, Ui.breed(this, i == 0 ? 0 : 10));
            Ui.Balk b = new Ui.Balk(this);
            b.zet(p.aantal(i) / (float) max, R.color.accent);
            LinearLayout.LayoutParams bp = Ui.breed(this, 4);
            bp.height = Ui.dp(this, 6);
            k.addView(b, bp);
        }
        if (totaal > 0) zacht(k, "Meestal " + p.waarom() + ".", 12);
        if (p.afgezien > 0) zacht(k, p.afgezien + "× toch niet geopend. Goed bezig.", totaal > 0 ? 2 : 8);

        afspraakKaart(r, p);

        kop("Aanpassen");
        k = kaart();
        k.addView(Ui.keuzeRij(this, "Doel per dag", Plan.tijd(p.doel), v -> Slot.vraag(this, () -> doelWijzigen(r, p))));
        if (r.morgen.containsKey("plan")) zacht(k, "Vanaf morgenochtend: " + r.omschrijf(this, "plan"), 4);
        Ui.balkknop(l, "Stoppen", v -> Slot.vraag(this, () -> Ui.dialoog(this).setTitle("Programma stoppen?")
                .setMessage("Een slechte week is geen reden om te stoppen: dan blijft je limiet gewoon een week staan.")
                .setPositiveButton("Doorgaan", null).setNegativeButton("Stoppen", (d, w) -> {
                    Ui.wijzig(this, p::stop);
                    toon();
                }).show()));
    }

    private void grafiek(Plan p) {
        if (p.weken.isEmpty()) return;
        kop("Gemiddeld per dag");
        List<Plan.Week> w = p.weken.subList(Math.max(0, p.weken.size() - 8), p.weken.size());
        long[] ms = new long[w.size()];
        String[] naam = new String[w.size()];
        for (int i = 0; i < ms.length; i++) {
            ms[i] = w.get(i).gemiddeld * 60_000L;
            naam[i] = "wk " + (p.weken.size() - ms.length + i + 1);
        }
        Ui.Week g = new Ui.Week(this);
        g.zet(ms, naam, ms.length - 1, null);
        kaart().addView(g, new LinearLayout.LayoutParams(-1, Ui.dp(this, 150)));
    }

    private void afspraakKaart(Regels r, Plan p) {
        kop("Je afspraak met jezelf");
        LinearLayout k = kaart();
        k.addView(Ui.tekst(this, p.afspraak(), 18, R.color.tekst, false));
        k.addView(Ui.knop(this, "Aanpassen", false, v -> {
            LinearLayout in = new LinearLayout(this);
            in.setOrientation(LinearLayout.VERTICAL);
            in.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
            EditText als = Ui.invoer(this, "ik me verveel", p.als), dan = Ui.invoer(this, "pak ik een boek", p.dan);
            for (EditText e : new EditText[]{als, dan}) {
                e.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
                e.setBackground(Ui.vlak(this, R.color.vulling, 24));
                in.addView(Ui.tekst(this, e == als ? "Als …" : "dan …", 14, R.color.zacht, false), Ui.breed(this, 8));
                in.addView(e, Ui.breed(this, 4));
            }
            Ui.dialoog(this).setTitle("Je afspraak").setView(in).setNegativeButton("Annuleren", null)
                    .setPositiveButton("Bewaren", (d, w) -> {
                        p.als = tekst(als, p.als);
                        p.dan = tekst(dan, p.dan);
                        r.bewaar();
                        toon();
                    }).show();
        }), Ui.breed(this, 12));
    }

    private void doelWijzigen(Regels r, Plan p) {
        String[] n = new String[DOEL.length];
        int sel = -1;
        for (int i = 0; i < n.length; i++) {
            n[i] = Plan.tijd(DOEL[i]);
            if (DOEL[i] == p.doel) sel = i;
        }
        Ui.dialoog(this).setTitle("Doel per dag").setSingleChoiceItems(n, sel, (d, i) -> {
            d.dismiss();
            Ui.wijzig(this, () -> p.zetDoel(DOEL[i]));
            toon();
        }).show();
    }

    private void terugblik(Regels r, Plan p) {
        Plan.Week w = p.weken.get(p.weken.size() - 1);
        LinearLayout k = kaart();
        k.addView(Ui.tekst(this, "Terugblik week " + p.weken.size(), 20, R.color.tekst, true));
        String s = "Gemiddeld " + Plan.tijd(w.gemiddeld) + " per dag.";
        if (w.limiet >= 0) s += " " + w.goed + " van de " + w.dagen + " dagen binnen je limiet van " + Plan.tijd(w.limiet) + ".";
        zacht(k, s, 4);
        if (!w.waarom.isEmpty()) zacht(k, "Je opende je apps meestal uit " + (w.waarom.startsWith("moe") ? "vermoeidheid" + w.waarom.substring(3)
                : w.waarom.startsWith("iets") ? "noodzaak" + w.waarom.substring(10) : w.waarom) + ".", 8);
        if (w.afgezien > 0) zacht(k, w.afgezien + "× heb je hem toch weggelegd.", 8);
        k.addView(Ui.tekst(this, p.stap == 0 ? "Er was te weinig gemeten, dus we kijken nog een week."
                : w.gelukt ? "Deze week: " + Plan.tijd(p.limiet()) + " per dag." : "Deze week weer " + Plan.tijd(p.limiet())
                + ". Geeft niet, het gaat om de lijn. Past je afspraak nog bij de momenten waarop het misging?", 16, R.color.tekst, true), Ui.breed(this, 12));
        k.addView(Ui.knop(this, "Verder", true, v -> {
            p.terugblik = false;
            r.bewaar();
            toon();
        }), Ui.breed(this, 14));
    }

    private void klaar(Regels r, Plan p) {
        LinearLayout k = kaart();
        k.addView(Ui.tekst(this, "Het is je gelukt", 24, R.color.tekst, true));
        zacht(k, "Van " + Plan.tijd(p.begin) + " naar " + Plan.tijd(p.weken.get(p.weken.size() - 1).gemiddeld) + " per dag. In totaal won je "
                + Plan.tijd(p.gewonnen()) + " terug.", 4);
        zacht(k, "De app stelt geen vragen meer. Wil je je limiet van " + Plan.tijd(p.doel) + " als steuntje houden, of probeer je het zonder?", 10);
        k.addView(Ui.knop(this, "Limiet houden", true, v -> {
            Groep g = new Groep();
            g.naam = "Mijn doel";
            g.apps = new java.util.HashSet<>(p.groep.apps);
            g.limiet = new int[]{p.doel, p.doel};
            r.groepen.add(g);
            p.stop();
            r.bewaar();
            finish();
        }), Ui.breed(this, 14));
        k.addView(Ui.knop(this, "Zonder limiet verder", false, v -> Slot.vraag(this, () -> {
            // Verdiend: dit hoeft niet tot morgen te wachten.
            p.stop();
            r.bewaar();
            finish();
        })), Ui.breed(this, 8));
        grafiek(p);
    }
}
