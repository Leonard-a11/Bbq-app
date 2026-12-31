package app.schermtijd;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Het spel: time-outs zijn gerechten op de barbecue, gehaalde doelen leveren kolen op. */
class Grill {
    static class Gerecht {
        final String teken, naam;
        final int minuten;

        Gerecht(String teken, String naam, int minuten) {
            this.teken = teken;
            this.naam = naam;
            this.minuten = minuten;
        }
    }

    static final Gerecht[] GERECHTEN = {new Gerecht("🌭", "Hotdog", 15), new Gerecht("🍔", "Hamburger", 30),
            new Gerecht("🍗", "Kippenpoot", 60), new Gerecht("🍖", "Spareribs", 120),
            new Gerecht("🥪", "Pulled pork", 240), new Gerecht("🥩", "Brisket", 480)};
    static final String[] RANG = {"Grillhulp", "Worstenbakker", "Grillmeester", "Rookmeester", "Pitmaster", "BBQ-legende"};
    static final int[] RANG_VANAF = {0, 150, 500, 1500, 4000, 10000};
    static final int DAGDOEL = 10, WEEKBONUS = 50, MAX_MINUTEN = 480;
    /** Straffen. Stoppen kost het dubbele van wat de time-out had opgeleverd. */
    static final int BOETE_MIN = 5, BOETE_EXTRA = 5, BOETE_DAG = 10, DIEPSTE = -100;
    private static final long BEDENKTIJD = 60_000;

    /** Een lopende time-out. */
    static class Kook {
        String sleutel, naam;
        long start, eind;
        boolean streng, mislukt;
        /** Hele telefoon dicht: nog eens dubbel. */
        boolean hard;

        /** Kolen zonder hittereeks. */
        int waarde() { return kolen(minuten(), streng) * (hard ? 2 : 1); }

        int boete() { return Math.max(BOETE_MIN, 2 * waarde()); }

        /** De eerste minuut kun je je nog bedenken. */
        boolean gratisStoppen(long nu) { return nu - start < BEDENKTIJD; }

        int minuten() { return (int) ((eind - start + 30_000) / 60_000); }

        Gerecht gerecht() { return Grill.gerecht(minuten()); }
    }

    /** Vrijwillige uitdaging met inzet: halen levert de winst op, niet halen kost de inzet. */
    static class Uitdaging {
        final String naam, uitleg;
        final int dagen, minMinuten, doel, winst, inzet;
        final boolean streng, telMinuten;

        Uitdaging(String naam, String uitleg, int dagen, int minMinuten, boolean streng, boolean telMinuten, int doel, int winst, int inzet) {
            this.naam = naam;
            this.uitleg = uitleg;
            this.dagen = dagen;
            this.minMinuten = minMinuten;
            this.streng = streng;
            this.telMinuten = telMinuten;
            this.doel = doel;
            this.winst = winst;
            this.inzet = inzet;
        }
    }

    static final Uitdaging[] UITDAGINGEN = {
            new Uitdaging("Lunchrush", "5 time-outs van minstens 30 minuten in 3 dagen", 3, 30, false, false, 5, 40, 20),
            new Uitdaging("Low & slow", "3 time-outs van minstens 2 uur in 7 dagen", 7, 120, false, false, 3, 80, 40),
            new Uitdaging("IJzeren discipline", "5 strenge time-outs van minstens 30 minuten in 7 dagen", 7, 30, true, false, 5, 100, 50),
            new Uitdaging("Marathon", "Samen 15 uur time-out in 7 dagen", 7, 15, false, true, 900, 150, 75)};

    /** Nummer van de lopende uitdaging of -1, de stand en tot wanneer. */
    int uitdaging = -1, voortgang;
    long uitdagingTot;
    /** Time-outs van minstens een kwartier achter elkaar gehaald; verhoogt de opbrengst. */
    int hitte;

    static int factor(int hitte) { return hitte >= 10 ? 3 : hitte >= 3 ? 2 : 1; }

    static int kolen(int minuten, boolean streng) { return Math.min(MAX_MINUTEN, minuten) / 5 * (streng ? 2 : 1); }

    void neemAan(int nr, long nu) {
        uitdaging = nr;
        voortgang = 0;
        uitdagingTot = nu + UITDAGINGEN[nr].dagen * 86_400_000L;
    }

    private void verlies(int kolen) {
        saldo = Math.max(Math.min(saldo, DIEPSTE), saldo - kolen);
        verdiend = Math.max(0, verdiend - kolen);
    }

    private void verlies(int kolen, List<String> berichten, String wat) {
        int rang = rang();
        verlies(kolen);
        berichten.add(wat + " −" + kolen + " kolen");
        if (rang() < rang) berichten.add("Gezakt naar " + RANG[rang()] + ".");
    }

    private void verbrand(Kook k) {
        aangebrand++;
        hitte = 0;
        verlies(k.boete());
    }

    static class Beloning {
        String naam;
        int prijs;
    }

    /** Alles wat ooit is verdiend (voor de rang) en wat nog te besteden is. */
    int verdiend, saldo, aangebrand;
    /** Dagen achter elkaar binnen de limieten. */
    int doelReeks;
    final Map<String, Integer> klaar = new HashMap<>(), goud = new HashMap<>();
    final List<Kook> opVuur = new ArrayList<>();
    final List<Beloning> beloningen = new ArrayList<>();
    private final Set<String> extraDagen = new TreeSet<>();
    /** Tot dit moment is time-outtijd al beloond; twee time-outs tegelijk tellen zo maar één keer. */
    private long betaaldTot;
    private String beoordeeldTot = "";

    static Gerecht gerecht(int minuten) {
        Gerecht g = null;
        for (Gerecht x : GERECHTEN) if (minuten >= x.minuten) g = x;
        return g;
    }

    int rang() {
        int r = 0;
        while (r + 1 < RANG.length && verdiend >= RANG_VANAF[r + 1]) r++;
        return r;
    }

    void start(String sleutel, String naam, long nu, long eind, boolean streng) {
        opVuur.removeIf(x -> x.sleutel.equals(sleutel));
        Kook k = new Kook();
        k.sleutel = sleutel;
        k.naam = naam;
        k.start = nu;
        k.eind = eind;
        k.streng = streng;
        opVuur.add(k);
    }

    /** Te vroeg gestopt: aangebrand, met boete. */
    void stop(String sleutel, long nu) {
        for (Kook k : opVuur)
            if (k.sleutel.equals(sleutel) && !k.mislukt && k.eind > nu && !k.gratisStoppen(nu)) verbrand(k);
        // Een al afgelopen time-out blijft staan; die wordt nog beloond.
        opVuur.removeIf(k -> k.sleutel.equals(sleutel) && k.eind > nu);
    }

    /** Extra tijd tijdens een time-out: het gerecht brandt aan. */
    boolean mislukt(String sleutel) {
        boolean ja = false;
        for (Kook k : opVuur) if (k.sleutel.equals(sleutel) && !k.mislukt) {
            k.mislukt = true;
            verbrand(k);
            ja = true;
        }
        return ja;
    }

    void boeteExtra() { verlies(BOETE_EXTRA); }

    void extraGenomen(LocalDate dag) {
        extraDagen.add(dag.toString());
        while (extraDagen.size() > 10) extraDagen.remove(extraDagen.iterator().next());
    }

    boolean extraOp(LocalDate dag) { return extraDagen.contains(dag.toString()); }

    /** Het gerecht dat als eerste klaar is, of null. */
    Kook eerste(long nu) {
        Kook e = null;
        for (Kook k : opVuur) if (!k.mislukt && k.eind > nu && (e == null || k.eind < e.eind)) e = k;
        return e;
    }

    Kook lopend(String sleutel) {
        for (Kook k : opVuur) if (k.sleutel.equals(sleutel) && !k.mislukt) return k;
        return null;
    }

    private void verdien(int kolen, List<String> berichten, String wat) {
        int rang = rang();
        verdiend += kolen;
        saldo += kolen;
        berichten.add(wat + " +" + kolen + (kolen == 1 ? " kool" : " kolen"));
        if (rang() > rang) berichten.add("Nieuwe rang: " + RANG[rang()] + "!");
    }

    /** Rondt afgelopen time-outs af. Geeft per beloning een bericht; leeg = niets veranderd, null nooit. */
    List<String> verwerk(long nu) {
        List<String> uit = new ArrayList<>();
        List<Kook> af = new ArrayList<>();
        for (Kook k : opVuur) if (k.eind <= nu) af.add(k);
        opVuur.removeAll(af);
        af.sort((a, b) -> Long.compare(a.eind, b.eind));
        for (Kook k : af) {
            if (k.mislukt) continue;
            int telt = (int) Math.max(0, (k.eind - Math.max(k.start, betaaldTot) + 30_000) / 60_000);
            betaaldTot = Math.max(betaaldTot, k.eind);
            int kolen = kolen(telt, k.streng) * (k.hard ? 2 : 1) * factor(hitte);
            if (telt >= 15) hitte++;
            telMee(telt, k);
            if (kolen == 0) continue;
            Gerecht g = k.gerecht();
            if (g != null && telt * 2 < k.minuten()) g = gerecht(telt);
            if (g != null) {
                klaar.merge(g.naam, 1, Integer::sum);
                if (k.streng) goud.merge(g.naam, 1, Integer::sum);
            }
            verdien(kolen, uit, g == null ? "Time-out gehaald!" : g.teken + " " + g.naam + " klaar!");
        }
        if (uitdaging >= 0) {
            Uitdaging u = UITDAGINGEN[uitdaging];
            if (voortgang >= u.doel) {
                uitdaging = -1;
                verdien(u.winst, uit, "Uitdaging " + u.naam + " gehaald!");
            } else if (nu >= uitdagingTot) {
                uitdaging = -1;
                verlies(u.inzet, uit, "Uitdaging " + u.naam + " niet gehaald.");
            }
        }
        return uit;
    }

    private void telMee(int minuten, Kook k) {
        if (uitdaging < 0 || k.eind > uitdagingTot) return;
        Uitdaging u = UITDAGINGEN[uitdaging];
        if (minuten >= u.minMinuten && (k.streng || !u.streng)) voortgang += u.telMinuten ? minuten : 1;
    }

    boolean moetBeoordelen(LocalDate vandaag) {
        return beoordeeldTot.isEmpty() || LocalDate.parse(beoordeeldTot).isBefore(vandaag.minusDays(1));
    }

    /** Beloont de doelen van afgesloten dagen. week = 7 dagen met vandaag als laatste. */
    List<String> beoordeel(Regels r, Teller week, Set<String> apps, LocalDate vandaag) {
        List<String> uit = new ArrayList<>();
        // Niet met terugwerkende kracht: tellen begint op de dag dat het spel er is.
        LocalDate gedaan = beoordeeldTot.isEmpty() ? vandaag.minusDays(1) : LocalDate.parse(beoordeeldTot);
        for (int i = 0; i < 6; i++) {
            LocalDate dag = vandaag.minusDays(6 - i);
            if (!dag.isAfter(gedaan)) continue;
            Map<String, Long> gebruik = week.dagen.get(i);
            if (r.heeftDaglimiet(dag)) {
                if (!extraOp(dag) && r.binnenLimieten(gebruik, dag)) {
                    doelReeks++;
                    verdien(DAGDOEL, uit, "Binnen je limieten gebleven!");
                    if (doelReeks % 7 == 0) verdien(WEEKBONUS, uit, doelReeks + " dagen op rij!");
                } else {
                    doelReeks = 0;
                    verlies(BOETE_DAG, uit, "Niet binnen je limieten gebleven.");
                }
            }
            long som = 0;
            int n = 0;
            for (int j = 0; j < i; j++) {
                long t = totaal(week.dagen.get(j), apps);
                if (t > 0) { som += t; n++; }
            }
            long die = totaal(gebruik, apps);
            if (n >= 3 && die > 0 && die < som / n) verdien(DAGDOEL, uit, "Minder schermtijd dan gemiddeld!");
        }
        beoordeeldTot = vandaag.minusDays(1).toString();
        return uit;
    }

    private static long totaal(Map<String, Long> gebruik, Set<String> apps) {
        long t = 0;
        for (Map.Entry<String, Long> e : gebruik.entrySet()) if (apps.contains(e.getKey())) t += e.getValue();
        return t;
    }

    boolean wisselIn(Beloning b) {
        if (saldo < b.prijs) return false;
        saldo -= b.prijs;
        return true;
    }

    JSONObject schrijf() throws JSONException {
        JSONArray vuur = new JSONArray(), bel = new JSONArray();
        for (Kook k : opVuur) vuur.put(new JSONObject().put("sleutel", k.sleutel).put("naam", k.naam).put("start", k.start)
                .put("eind", k.eind).put("streng", k.streng).put("mislukt", k.mislukt).put("hard", k.hard));
        for (Beloning b : beloningen) bel.put(new JSONObject().put("naam", b.naam).put("prijs", b.prijs));
        return new JSONObject().put("verdiend", verdiend).put("saldo", saldo).put("aangebrand", aangebrand)
                .put("doelReeks", doelReeks).put("hitte", hitte)
                .put("uitdaging", uitdaging).put("voortgang", voortgang).put("uitdagingTot", uitdagingTot).put("klaar", new JSONObject(klaar)).put("goud", new JSONObject(goud))
                .put("opVuur", vuur).put("beloningen", bel).put("extraDagen", new JSONArray(extraDagen))
                .put("betaaldTot", betaaldTot).put("beoordeeldTot", beoordeeldTot);
    }

    void lees(JSONObject o) throws JSONException {
        verdiend = o.getInt("verdiend");
        saldo = o.getInt("saldo");
        aangebrand = o.getInt("aangebrand");
        doelReeks = o.getInt("doelReeks");
        // Vanaf 2.4
        hitte = o.optInt("hitte");
        uitdaging = o.optInt("uitdaging", -1);
        if (uitdaging >= UITDAGINGEN.length) uitdaging = -1;
        voortgang = o.optInt("voortgang");
        uitdagingTot = o.optLong("uitdagingTot");
        betaaldTot = o.getLong("betaaldTot");
        beoordeeldTot = o.getString("beoordeeldTot");
        aantallen(o.getJSONObject("klaar"), klaar);
        aantallen(o.getJSONObject("goud"), goud);
        JSONArray a = o.getJSONArray("opVuur");
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.getJSONObject(i);
            Kook k = new Kook();
            k.sleutel = j.getString("sleutel");
            k.naam = j.getString("naam");
            k.start = j.getLong("start");
            k.eind = j.getLong("eind");
            k.streng = j.getBoolean("streng");
            k.mislukt = j.getBoolean("mislukt");
            k.hard = j.optBoolean("hard");
            opVuur.add(k);
        }
        a = o.getJSONArray("beloningen");
        for (int i = 0; i < a.length(); i++) {
            Beloning b = new Beloning();
            b.naam = a.getJSONObject(i).getString("naam");
            b.prijs = a.getJSONObject(i).getInt("prijs");
            beloningen.add(b);
        }
        a = o.getJSONArray("extraDagen");
        for (int i = 0; i < a.length(); i++) extraDagen.add(a.getString(i));
    }

    private static void aantallen(JSONObject j, Map<String, Integer> in) throws JSONException {
        for (Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); in.put(k, j.getInt(k)); }
    }
}
