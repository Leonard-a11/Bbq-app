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
    static final int[] RANG_VANAF = {0, 100, 300, 700, 1500, 3000};
    static final int DAGDOEL = 10, WEEKBONUS = 50, MAX_MINUTEN = 480;

    /** Een lopende time-out. */
    static class Kook {
        String sleutel, naam;
        long start, eind;
        boolean streng, mislukt;

        int minuten() { return (int) ((eind - start + 30_000) / 60_000); }

        Gerecht gerecht() { return Grill.gerecht(minuten()); }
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
        stop(sleutel);
        Kook k = new Kook();
        k.sleutel = sleutel;
        k.naam = naam;
        k.start = nu;
        k.eind = eind;
        k.streng = streng;
        opVuur.add(k);
    }

    /** Te vroeg gestopt: aangebrand. */
    void stop(String sleutel) {
        if (opVuur.removeIf(k -> k.sleutel.equals(sleutel) && !k.mislukt)) aangebrand++;
        opVuur.removeIf(k -> k.sleutel.equals(sleutel));
    }

    /** Extra tijd tijdens een time-out: het gerecht telt niet meer. */
    void mislukt(String sleutel) {
        for (Kook k : opVuur) if (k.sleutel.equals(sleutel) && !k.mislukt) {
            k.mislukt = true;
            aangebrand++;
        }
    }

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
            int kolen = Math.min(MAX_MINUTEN, telt) / 5 * (k.streng ? 2 : 1);
            if (kolen == 0) continue;
            Gerecht g = k.gerecht();
            if (g != null && telt * 2 < k.minuten()) g = gerecht(telt);
            if (g != null) {
                klaar.merge(g.naam, 1, Integer::sum);
                if (k.streng) goud.merge(g.naam, 1, Integer::sum);
            }
            verdien(kolen, uit, g == null ? "Time-out gehaald!" : g.teken + " " + g.naam + " klaar!");
        }
        return uit;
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
                } else doelReeks = 0;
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
                .put("eind", k.eind).put("streng", k.streng).put("mislukt", k.mislukt));
        for (Beloning b : beloningen) bel.put(new JSONObject().put("naam", b.naam).put("prijs", b.prijs));
        return new JSONObject().put("verdiend", verdiend).put("saldo", saldo).put("aangebrand", aangebrand)
                .put("doelReeks", doelReeks).put("klaar", new JSONObject(klaar)).put("goud", new JSONObject(goud))
                .put("opVuur", vuur).put("beloningen", bel).put("extraDagen", new JSONArray(extraDagen))
                .put("betaaldTot", betaaldTot).put("beoordeeldTot", beoordeeldTot);
    }

    void lees(JSONObject o) throws JSONException {
        verdiend = o.getInt("verdiend");
        saldo = o.getInt("saldo");
        aangebrand = o.getInt("aangebrand");
        doelReeks = o.getInt("doelReeks");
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
