package app.schermtijd;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Programma om een gewoonte af te leren. Week 1 alleen kijken, daarna zakt de gezamenlijke limiet in zeven
 * stappen naar het doel. Ging een week niet, dan blijft de stap staan. De laatste stappen bouwen de hulp af.
 */
class Plan {
    static final int STAPPEN = 7, AFBOUW = 6, KLAAR = STAPPEN + 1;
    static final String[] REDEN = {"Verveling", "Gewoonte", "Moe", "Iets nodig"};
    static final int NODIG = 3;
    private static final String[] DAGDEEL = {"'s nachts", "'s ochtends", "'s middags", "'s avonds"};
    /** Zo kort weg (even een code kopiëren) telt als dezelfde keer; daarna komt de vraag opnieuw. */
    private static final long ZELFDE_KEER = 15_000;

    static class Week {
        int limiet = -1, gemiddeld, goed, dagen, afgezien;
        String waarom = "";
        boolean gelukt;
    }

    /** De apps met hun gezamenlijke limiet; telt in Regels mee als een categorie. */
    final Groep groep = new Groep();
    { groep.id = "plan"; groep.naam = "Programma"; }
    boolean actief, terugblik;
    /** 0 = meten, 1 t/m STAPPEN = limiet zakt, KLAAR. */
    int stap;
    int doel = 30, begin, afgezien;
    String als = "ik me verveel", dan = "loop ik een rondje of pak ik een boek";
    private LocalDate weekStart, minderVanaf, verwerkt, gevraagdOp;
    /** Minuten per dag. */
    final TreeMap<String, Integer> dagen = new TreeMap<>();
    final List<Week> weken = new ArrayList<>();
    /** Deze week, per "reden|dagdeel". */
    final Map<String, Integer> redenen = new HashMap<>();
    private final Map<String, Long> gezien = new HashMap<>();
    /** "Laat maar" gekozen: zodra de app echt weg is, komt de vraag bij terugkeer meteen weer. */
    private final Set<String> afgewezen = new HashSet<>();

    void start(Set<String> apps, int doel, String als, String dan, LocalDate vandaag) {
        groep.apps = new TreeSet<>(apps);
        this.doel = doel;
        this.als = als;
        this.dan = dan;
        actief = true;
        terugblik = false;
        stap = begin = afgezien = 0;
        weekStart = verwerkt = vandaag;
        minderVanaf = gevraagdOp = null;
        dagen.clear();
        weken.clear();
        redenen.clear();
        gezien.clear();
        afgewezen.clear();
        zetLimiet();
    }

    void stop() {
        actief = false;
        zetLimiet();
    }

    String afspraak() { return "Als " + als + ", dan " + dan + "."; }

    boolean afbouwen() { return actief && stap >= AFBOUW; }

    int limiet(int stap) {
        if (stap == 0) return -1;
        int van = Math.max(begin, doel), min = van - (van - doel) * Math.min(stap, STAPPEN) / STAPPEN;
        // Op vijf minuten naar boven, maar nooit boven het begin uit.
        return stap >= STAPPEN ? doel : Math.min(van, (min + 4) / 5 * 5);
    }

    int limiet() { return actief ? limiet(stap) : -1; }

    void zetLimiet() { groep.limiet = new int[]{limiet(), limiet()}; }

    void zetDoel(int min) {
        doel = min;
        zetLimiet();
    }

    int weekNummer() { return weken.size() + 1; }

    int dagVanWeek(LocalDate vandaag) { return (int) Math.min(7, java.time.temporal.ChronoUnit.DAYS.between(weekStart, vandaag) + 1); }

    // --- elke dag ---

    boolean moetVerwerken(LocalDate vandaag) { return actief && stap < KLAAR && verwerkt.isBefore(vandaag); }

    /** week = 7 dagen met vandaag als laatste. Geeft een bericht per afgesloten week. */
    List<String> verwerk(List<Map<String, Long>> week, LocalDate vandaag) {
        List<String> uit = new ArrayList<>();
        for (int i = 0; i < week.size() - 1; i++) {
            LocalDate d = vandaag.minusDays(week.size() - 1 - i);
            // Een dag helemaal zonder gegevens telt niet als een goede dag.
            if (!d.isBefore(verwerkt) && !week.get(i).isEmpty()) dagen.put(d.toString(), (int) (groep.gebruikt(week.get(i)) / 60_000));
        }
        verwerkt = vandaag;
        while (stap < KLAAR && !vandaag.isBefore(weekStart.plusDays(7))) uit.add(sluitWeek());
        while (dagen.size() > 150) dagen.pollFirstEntry();
        return uit;
    }

    private String sluitWeek() {
        Week w = new Week();
        w.limiet = limiet();
        int som = 0;
        for (int i = 0; i < 7; i++) {
            Integer m = dagen.get(weekStart.plusDays(i).toString());
            if (m == null) continue;
            w.dagen++;
            som += m;
            // Een minuut speling voor het afsluiten van de app.
            if (w.limiet < 0 || m <= w.limiet + 1) w.goed++;
        }
        w.gemiddeld = w.dagen == 0 ? 0 : som / w.dagen;
        w.gelukt = w.dagen > 0 && w.goed * 7 >= w.dagen * 4;
        w.waarom = waarom();
        w.afgezien = afgezien;
        weken.add(w);
        weekStart = weekStart.plusDays(7);
        redenen.clear();
        afgezien = 0;
        terugblik = true;
        if (stap == 0 && w.dagen > 0) {
            begin = w.gemiddeld;
            minderVanaf = weekStart;
        }
        if (w.gelukt) stap++;
        zetLimiet();
        if (stap == KLAAR) return "Je hebt het programma gehaald!";
        return "Week " + weken.size() + " zit erop. " + (stap == 0 ? "We meten nog een week." : w.limiet < 0 ? "Je limiet wordt " + tijd(limiet()) + "."
                : w.gelukt ? w.goed + " van " + w.dagen + " dagen gelukt. Je limiet wordt " + tijd(limiet()) + "."
                : "Nog een week op " + tijd(limiet()) + ". Geeft niet, het gaat om de lijn.");
    }

    static String tijd(int min) { return Tijd.duur(min * 60_000L); }

    /** Minuten minder dan in de meetweek, alles opgeteld. */
    int gewonnen() {
        if (minderVanaf == null) return 0;
        int som = 0;
        for (int m : dagen.tailMap(minderVanaf.toString()).values()) som += begin - m;
        return Math.max(0, som);
    }

    // --- de vraag bij het openen ---

    /** Bij elke controle voor een app in beeld: moet nu de vraag komen? */
    boolean vraag(String app, long nu) {
        if (!actief || stap == KLAAR || !groep.apps.contains(app)) return false;
        Long vorige = gezien.put(app, nu);
        if (vorige != null && nu - vorige < ZELFDE_KEER) return false;
        LocalDate vandaag = Teller.datum(nu, ZoneId.systemDefault());
        if (afbouwen() && vandaag.equals(gevraagdOp)) return false;
        gevraagdOp = vandaag;
        return true;
    }

    void laatMaar(String app) {
        afgezien++;
        afgewezen.add(app);
    }

    /** Extra tijd genomen: dan niet ook nog eens vragen waarom. */
    void netGeopend(String app, long nu) { if (gezien.containsKey(app)) gezien.put(app, nu); }

    /** Bij elke controle, voor de vragen. */
    void inBeeld(Set<String> open) {
        for (String a : new ArrayList<>(afgewezen)) if (!open.contains(a)) {
            afgewezen.remove(a);
            vergeet(a);
        }
    }

    /** Niet beantwoord: de volgende keer opnieuw vragen. */
    void vergeet(String app) {
        gezien.remove(app);
        gevraagdOp = null;
    }

    void antwoord(int reden, long nu) {
        int deel = Instant.ofEpochMilli(nu).atZone(ZoneId.systemDefault()).getHour() / 6;
        redenen.merge(reden + "|" + deel, 1, Integer::sum);
    }

    int aantal(int reden) {
        int n = 0;
        for (Map.Entry<String, Integer> e : redenen.entrySet()) if (e.getKey().startsWith(reden + "|")) n += e.getValue();
        return n;
    }

    /** "verveling, vooral 's avonds", of leeg. */
    String waarom() {
        int meest = -1, max = 0;
        for (int i = 0; i < REDEN.length; i++) if (aantal(i) > max) { max = aantal(i); meest = i; }
        if (meest < 0) return "";
        int deel = 0;
        for (int d = 1; d < 4; d++)
            if (redenen.getOrDefault(meest + "|" + d, 0) > redenen.getOrDefault(meest + "|" + deel, 0)) deel = d;
        return REDEN[meest].toLowerCase(java.util.Locale.ROOT) + ", vooral " + DAGDEEL[deel];
    }

    // --- opslag ---

    JSONObject schrijf() throws JSONException {
        JSONArray w = new JSONArray();
        for (Week x : weken) w.put(new JSONObject().put("limiet", x.limiet).put("gemiddeld", x.gemiddeld).put("goed", x.goed)
                .put("dagen", x.dagen).put("afgezien", x.afgezien).put("waarom", x.waarom).put("gelukt", x.gelukt));
        return new JSONObject().put("apps", new JSONArray(groep.apps)).put("actief", actief).put("terugblik", terugblik).put("stap", stap)
                .put("doel", doel).put("begin", begin).put("afgezien", afgezien).put("als", als).put("dan", dan)
                .put("weekStart", tekst(weekStart)).put("minderVanaf", tekst(minderVanaf)).put("verwerkt", tekst(verwerkt))
                .put("gevraagdOp", tekst(gevraagdOp)).put("dagen", new JSONObject(dagen)).put("weken", w).put("redenen", new JSONObject(redenen));
    }

    private static String tekst(LocalDate d) { return d == null ? "" : d.toString(); }

    private static LocalDate datum(String s) { return s.isEmpty() ? null : LocalDate.parse(s); }

    void lees(JSONObject o) throws JSONException {
        groep.apps = new TreeSet<>();
        for (int i = 0; i < o.getJSONArray("apps").length(); i++) groep.apps.add(o.getJSONArray("apps").getString(i));
        actief = o.getBoolean("actief");
        terugblik = o.getBoolean("terugblik");
        stap = o.getInt("stap");
        doel = o.getInt("doel");
        begin = o.getInt("begin");
        afgezien = o.getInt("afgezien");
        als = o.getString("als");
        dan = o.getString("dan");
        weekStart = datum(o.getString("weekStart"));
        minderVanaf = datum(o.getString("minderVanaf"));
        verwerkt = datum(o.getString("verwerkt"));
        gevraagdOp = datum(o.getString("gevraagdOp"));
        getallen(o.getJSONObject("dagen"), dagen);
        getallen(o.getJSONObject("redenen"), redenen);
        JSONArray a = o.getJSONArray("weken");
        for (int i = 0; i < a.length(); i++) {
            JSONObject j = a.getJSONObject(i);
            Week w = new Week();
            w.limiet = j.getInt("limiet");
            w.gemiddeld = j.getInt("gemiddeld");
            w.goed = j.getInt("goed");
            w.dagen = j.getInt("dagen");
            w.afgezien = j.getInt("afgezien");
            w.waarom = j.getString("waarom");
            w.gelukt = j.getBoolean("gelukt");
            weken.add(w);
        }
        zetLimiet();
    }

    private static void getallen(JSONObject j, Map<String, Integer> in) throws JSONException {
        for (Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); in.put(k, j.getInt(k)); }
    }
}
