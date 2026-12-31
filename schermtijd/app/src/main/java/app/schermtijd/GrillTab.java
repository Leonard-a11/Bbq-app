package app.schermtijd;

import android.app.Activity;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;

/** Tabblad met de barbecue, kolen, dagdoelen, gerechten en beloningen. */
class GrillTab {
    private final Activity a;
    private final LinearLayout kolom;
    private final Runnable timeout;
    private String stand = "";
    private TextView rest, eind;
    private Ui.Balk gaar;

    GrillTab(Activity a, LinearLayout kolom, Runnable timeout) {
        this.a = a;
        this.kolom = kolom;
        this.timeout = timeout;
    }

    /** Elke seconde aangeroepen; bouwt alleen opnieuw als er iets veranderd is. */
    void ververs(long vandaagMs, long gemiddeld) {
        Regels r = Regels.van(a);
        Grill g = r.grill;
        long nu = Tijd.nu();
        LocalDate dag = Tijd.vandaag();
        Grill.Kook k = g.eerste(nu);
        int limiet = !r.heeftDaglimiet(dag) ? -1 : g.extraOp(dag) || !r.binnenLimieten(Meter.vandaag(), dag) ? 0 : 1;
        int minder = gemiddeld < 0 ? -1 : vandaagMs < gemiddeld ? 1 : 0;
        StringBuilder s = new StringBuilder().append(k == null ? "" : k.sleutel + k.eind).append('|').append(g.saldo).append('|')
                .append(g.verdiend).append('|').append(g.aangebrand).append('|').append(g.klaar).append(limiet).append(minder)
                .append(g.opVuur.size()).append('|').append(g.doelReeks).append('|').append(g.hitte)
                .append('|').append(g.uitdaging).append('/').append(g.voortgang);
        for (Grill.Beloning b : g.beloningen) s.append('|').append(b.naam).append(b.prijs);
        if (!s.toString().equals(stand)) {
            stand = s.toString();
            bouw(r, g, k, limiet, minder);
        }
        if (g.uitdaging >= 0) eind.setText(eindTekst(g, nu));
        if (k != null) {
            rest.setText("Nog " + Tijd.over(k.eind - nu) + " · " + k.naam);
            gaar.zet((nu - k.start) / (float) (k.eind - k.start), R.color.vuur);
        }
    }

    private LinearLayout kaart(String kop) {
        LinearLayout l = Ui.kaart(a);
        if (kop != null) l.addView(Ui.tekst(a, kop, 16, R.color.tekst, true));
        kolom.addView(l, Ui.breed(a, kolom.getChildCount() == 0 ? 12 : 8));
        return l;
    }

    private void bouw(Regels r, Grill g, Grill.Kook k, int limiet, int minder) {
        kolom.removeAllViews();

        LinearLayout l = kaart(null);
        Grill.Gerecht ger = k == null ? null : k.gerecht();
        GrillView v = new GrillView(a);
        v.zet(k == null ? "" : ger == null ? "🍢" : ger.teken, k != null);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        l.addView(v, new LinearLayout.LayoutParams(-1, Ui.dp(a, 184)));
        TextView kop = Ui.tekst(a, k == null ? "De grill is koud" : (ger == null ? "Een klein hapje" : ger.naam) + " op het vuur"
                + (k.streng ? " ⭐" : ""), 20, R.color.tekst, true);
        kop.setGravity(Gravity.CENTER);
        l.addView(kop, Ui.breed(a, 8));
        rest = Ui.tekst(a, k == null ? "Start een time-out en leg er iets op. Stop je te vroeg, dan brandt het aan en verlies je kolen." : "", 14, R.color.zacht, false);
        rest.setGravity(Gravity.CENTER);
        l.addView(rest, Ui.breed(a, 2));
        if (k != null) {
            gaar = new Ui.Balk(a);
            LinearLayout.LayoutParams p = Ui.breed(a, 12);
            p.height = Ui.dp(a, 8);
            l.addView(gaar, p);
            TextView inzet = Ui.tekst(a, "Volhouden: +" + k.waarde() * Grill.factor(g.hitte) + "   ·   Stoppen: −" + k.boete(), 15, R.color.tekst, true);
            inzet.setGravity(Gravity.CENTER);
            l.addView(inzet, Ui.breed(a, 12));
        } else l.addView(Ui.knop(a, "Time-out starten", true, x -> timeout.run()), Ui.breed(a, 14));

        l.addView(Ui.knop(a, "🔥 Hardcore: hele telefoon dicht", false, x -> Ui.vraagHardcore(a)), Ui.breed(a, k == null ? 10 : 14));

        int rang = g.rang();
        l = kaart(null);
        LinearLayout rij = Ui.rij(a);
        LinearLayout links = new LinearLayout(a);
        links.setOrientation(LinearLayout.VERTICAL);
        links.addView(Ui.tekst(a, Grill.RANG[rang], 20, R.color.tekst, true));
        boolean top = rang == Grill.RANG.length - 1;
        links.addView(Ui.tekst(a, top ? "De hoogste rang" : "Nog " + (Grill.RANG_VANAF[rang + 1] - g.verdiend) + " tot " + Grill.RANG[rang + 1],
                14, R.color.zacht, false));
        rij.addView(links, Ui.rest());
        LinearLayout rechts = new LinearLayout(a);
        rechts.setOrientation(LinearLayout.VERTICAL);
        rechts.setGravity(Gravity.END);
        rechts.addView(Ui.tekst(a, String.valueOf(g.saldo).replace("-", "−"), 26, g.saldo < 0 ? R.color.rood : R.color.vuur, true));
        rechts.addView(Ui.tekst(a, g.saldo == 1 ? "kool" : "kolen", 14, R.color.zacht, false));
        rij.addView(rechts);
        l.addView(rij);
        if (!top) {
            Ui.Balk b = new Ui.Balk(a);
            int van = Grill.RANG_VANAF[rang];
            b.zet((g.verdiend - van) / (float) (Grill.RANG_VANAF[rang + 1] - van), R.color.vuur);
            LinearLayout.LayoutParams p = Ui.breed(a, 12);
            p.height = Ui.dp(a, 8);
            l.addView(b, p);
        }

        int factor = Grill.factor(g.hitte);
        l.addView(Ui.tekst(a, "🔥 Hittereeks: " + g.hitte + (factor > 1 ? " · alle time-outs ×" + factor : ""), 16, R.color.tekst, true), Ui.breed(a, 14));
        l.addView(Ui.tekst(a, factor == 3 ? "Maximale hitte. Eén keer aanbranden en je bent hem kwijt."
                : "Nog " + ((factor == 1 ? 3 : 10) - g.hitte) + " time-outs van 15 min of meer op rij tot ×" + (factor + 1)
                + ". Aanbranden zet hem op 0.", 13, R.color.zacht, false), Ui.breed(a, 2));

        uitdaging(r, g);

        l = kaart("Doelen van vandaag");
        doel(l, "Binnen je limieten blijven", limiet == -1 ? "Stel eerst een limiet in" : limiet == 1 ? "Op schema"
                + (g.doelReeks > 0 ? " · " + g.doelReeks + " op rij" : "") : "Vandaag niet gelukt", limiet);
        doel(l, "Minder schermtijd dan gemiddeld", minder == -1 ? "Nog te weinig dagen gemeten" : minder == 1 ? "Op schema" : "Boven je gemiddelde", minder);
        l.addView(Ui.tekst(a, "Morgen volgt de afrekening. Over je limiet of extra tijd genomen: −" + Grill.BOETE_DAG + ". Elke 7 dagen op rij binnen je limieten: +" + Grill.WEEKBONUS + ".",
                13, R.color.zacht, false), Ui.breed(a, 10));

        l = kaart("Jouw gerechten");
        LinearLayout drie = null;
        for (int i = 0; i < Grill.GERECHTEN.length; i++) {
            if (i % 3 == 0) l.addView(drie = Ui.rij(a), Ui.breed(a, 12));
            Grill.Gerecht x = Grill.GERECHTEN[i];
            int n = g.klaar.getOrDefault(x.naam, 0), goud = g.goud.getOrDefault(x.naam, 0);
            LinearLayout vak = new LinearLayout(a);
            vak.setOrientation(LinearLayout.VERTICAL);
            vak.setGravity(Gravity.CENTER);
            TextView t = Ui.tekst(a, x.teken, 34, R.color.tekst, false);
            t.setAlpha(n == 0 ? .25f : 1);
            vak.addView(t);
            vak.addView(Ui.tekst(a, x.naam, 13, R.color.tekst, n > 0));
            vak.addView(Ui.tekst(a, n == 0 ? Tijd.duur(x.minuten * 60_000L) : n + "×" + (goud > 0 ? " · " + goud + " ⭐" : ""), 13, R.color.zacht, false));
            for (int j = 0; j < vak.getChildCount(); j++) ((TextView) vak.getChildAt(j)).setGravity(Gravity.CENTER);
            drie.addView(vak, Ui.rest());
        }
        l.addView(Ui.tekst(a, "Elke 5 minuten time-out is 1 kool. Streng telt dubbel en geeft een ster. Stoppen kost het dubbele (hittereeks niet meegerekend), extra tijd bij een limiet kost "
                + Grill.BOETE_EXTRA + "."
                + (g.aangebrand > 0 ? " Aangebrand: " + g.aangebrand + "×." : ""), 13, R.color.zacht, false), Ui.breed(a, 14));

        l = kaart("Sparen voor een beloning");
        if (g.beloningen.isEmpty()) l.addView(Ui.tekst(a, "Bedenk zelf iets leuks, bijvoorbeeld een mooi stuk vlees voor 300 kolen.",
                14, R.color.zacht, false), Ui.breed(a, 4));
        for (Grill.Beloning b : g.beloningen) beloning(l, r, g, b);
        l.addView(Ui.knop(a, "Beloning toevoegen", false, x -> Slot.vraag(a, this::nieuw)), Ui.breed(a, 14));
    }

    private static String eindTekst(Grill g, long nu) {
        long ms = Math.max(0, g.uitdagingTot - nu);
        return ms >= 86_400_000 ? "Nog " + ms / 86_400_000 + " d " + ms / 3_600_000 % 24 + " u" : "Nog " + Tijd.over(ms);
    }

    private void uitdaging(Regels r, Grill g) {
        if (g.uitdaging >= 0) {
            Grill.Uitdaging u = Grill.UITDAGINGEN[g.uitdaging];
            LinearLayout l = kaart("Uitdaging: " + u.naam);
            l.addView(Ui.tekst(a, u.uitleg, 14, R.color.zacht, false), Ui.breed(a, 2));
            Ui.Balk b = new Ui.Balk(a);
            b.zet(g.voortgang / (float) u.doel, R.color.vuur);
            LinearLayout.LayoutParams p = Ui.breed(a, 12);
            p.height = Ui.dp(a, 8);
            l.addView(b, p);
            LinearLayout rij = Ui.rij(a);
            rij.addView(Ui.tekst(a, u.telMinuten ? Tijd.duur(g.voortgang * 60_000L) + " van " + Tijd.duur(u.doel * 60_000L)
                    : g.voortgang + " van " + u.doel, 15, R.color.tekst, true), Ui.rest());
            eind = Ui.tekst(a, eindTekst(g, Tijd.nu()), 14, R.color.zacht, false);
            rij.addView(eind);
            l.addView(rij, Ui.breed(a, 8));
            l.addView(Ui.tekst(a, "Halen: +" + u.winst + "   ·   Niet halen: −" + u.inzet, 14, R.color.vuur, true), Ui.breed(a, 6));
            return;
        }
        LinearLayout l = kaart("Durf je een uitdaging aan?");
        for (int i = 0; i < Grill.UITDAGINGEN.length; i++) {
            Grill.Uitdaging u = Grill.UITDAGINGEN[i];
            int nr = i;
            LinearLayout rij = Ui.rij(a), t = new LinearLayout(a);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(0, 0, Ui.dp(a, 12), 0);
            t.addView(Ui.tekst(a, u.naam, 16, R.color.tekst, true));
            t.addView(Ui.tekst(a, u.uitleg, 14, R.color.zacht, false));
            t.addView(Ui.tekst(a, "+" + u.winst + " of −" + u.inzet, 14, R.color.vuur, true));
            rij.addView(t, Ui.rest());
            TextView k = Ui.knop(a, "Doe ik", false, x -> Ui.dialoog(a).setTitle(u.naam)
                    .setMessage(u.uitleg + ". Haal je het, dan krijg je " + u.winst + " kolen. Zo niet, dan ben je er " + u.inzet
                            + " kwijt. Terugkrabbelen kan niet.")
                    .setPositiveButton("Ik doe het", (d, w) -> { g.neemAan(nr, Tijd.nu()); r.bewaar(); toonOpnieuw(); })
                    .setNegativeButton("Toch niet", null).show());
            k.setContentDescription("Uitdaging " + u.naam + " aannemen");
            rij.addView(k);
            l.addView(rij, Ui.breed(a, 14));
        }
    }

    private void doel(LinearLayout l, String naam, String stand, int gehaald) {
        LinearLayout r = Ui.rij(a);
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.tekst(a, naam, 16, R.color.tekst, false));
        t.addView(Ui.tekst(a, stand, 14, gehaald == 0 ? R.color.rood : gehaald == 1 ? R.color.accent : R.color.zacht, false));
        r.addView(t, Ui.rest());
        r.addView(Ui.tekst(a, "+" + Grill.DAGDOEL, 17, gehaald == 1 ? R.color.vuur : R.color.zacht, true));
        l.addView(r, Ui.breed(a, 12));
    }

    private void beloning(LinearLayout l, Regels r, Grill g, Grill.Beloning b) {
        boolean kan = g.saldo >= b.prijs;
        LinearLayout rij = Ui.rij(a);
        LinearLayout t = new LinearLayout(a);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(Ui.tekst(a, b.naam, 16, R.color.tekst, true));
        t.addView(Ui.tekst(a, kan ? b.prijs + " kolen, je hebt genoeg!" : Math.max(0, g.saldo) + " van " + b.prijs + " kolen", 14, R.color.zacht, false));
        t.setOnClickListener(x -> Slot.vraag(a, () -> Ui.dialoog(a).setMessage("Beloning " + b.naam + " weghalen? Je houdt je kolen.")
                .setPositiveButton("Weghalen", (d, w) -> { g.beloningen.remove(b); r.bewaar(); toonOpnieuw(); })
                .setNegativeButton("Annuleren", null).show()));
        rij.addView(t, Ui.rest());
        if (kan) rij.addView(Ui.knop(a, "Inwisselen", true, x -> Slot.vraag(a, () -> Ui.dialoog(a)
                .setMessage(b.naam + " inwisselen voor " + b.prijs + " kolen?")
                .setPositiveButton("Inwisselen", (d, w) -> {
                    if (!g.wisselIn(b)) return;
                    r.bewaar();
                    toonOpnieuw();
                    Toast.makeText(a, "Verdiend! Geniet van: " + b.naam, Toast.LENGTH_LONG).show();
                }).setNegativeButton("Annuleren", null).show())));
        l.addView(rij, Ui.breed(a, 14));
        Ui.Balk balk = new Ui.Balk(a);
        balk.zet(g.saldo / (float) b.prijs, R.color.vuur);
        LinearLayout.LayoutParams p = Ui.breed(a, 8);
        p.height = Ui.dp(a, 6);
        l.addView(balk, p);
    }

    /** De volgende verversing (binnen een seconde) bouwt opnieuw. */
    private void toonOpnieuw() { stand = ""; }

    private void nieuw() {
        LinearLayout l = new LinearLayout(a);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(Ui.dp(a, 20), Ui.dp(a, 12), Ui.dp(a, 20), Ui.dp(a, 12));
        EditText naam = Ui.invoer(a, "Wat krijg je?", ""), prijs = Ui.invoer(a, "Hoeveel kolen?", "");
        prijs.setInputType(InputType.TYPE_CLASS_NUMBER);
        prijs.setFilters(new InputFilter[]{new InputFilter.LengthFilter(5)});
        for (EditText e : new EditText[]{naam, prijs}) {
            e.setBackground(Ui.vlak(a, R.color.vulling, 24));
            l.addView(e, Ui.breed(a, 8));
        }
        Ui.dialoog(a).setTitle("Nieuwe beloning").setView(l).setNegativeButton("Annuleren", null)
                .setPositiveButton("Toevoegen", (d, w) -> {
                    String n = naam.getText().toString().trim(), p = prijs.getText().toString();
                    int kolen = p.isEmpty() ? 0 : Integer.parseInt(p);
                    if (n.isEmpty() || kolen == 0) {
                        Toast.makeText(a, "Vul een naam en een aantal kolen in", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Grill.Beloning b = new Grill.Beloning();
                    b.naam = n;
                    b.prijs = kolen;
                    Regels r = Regels.van(a);
                    r.grill.beloningen.add(b);
                    r.bewaar();
                }).show();
    }
}
