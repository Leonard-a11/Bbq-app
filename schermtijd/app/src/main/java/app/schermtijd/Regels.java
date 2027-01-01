package app.schermtijd;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.Objects;

/** Alle ingestelde limieten en bloktijden, plus de extra tijd van vandaag. */
class Regels {
    int extraMin = 5, extraKeerMax = 3, waarschuwMin = 5;
    /** Zout en hash van de pincode, of leeg. */
    String pin = "";
    /** Naam van de categorie onder de sneltegel. */
    String snel = "";
    private String reeksBegin = "";

    /** Minuten per dag: [ma t/m vr, za en zo]; -1 = geen limiet. */
    final Map<String, int[]> limieten = new HashMap<>();
    final List<Blok> blokken = new ArrayList<>();
    final List<Groep> groepen = new ArrayList<>();
    /** "Alles tegelijk"; de apps worden bij het starten van een time-out vastgelegd. */
    final Groep alles = new Groep();
    { alles.naam = "Alle apps"; alles.id = "alles"; }
    final Grill grill = new Grill();
    final Plan plan = new Plan();
    /** Versoepelen gaat pas de volgende ochtend in. */
    boolean traag;
    /** Uitgestelde wijzigingen: wat (zie momentopname) naar de nieuwe toestand, of "" voor weg. */
    final Map<String, String> morgen = new LinkedHashMap<>();
    private long morgenOp;
    /** Net gewijzigd: toestand ervoor en wanneer. Een vergissing mag meteen terug. */
    private final Map<String, Object[]> net = new HashMap<>();
    /** Time-out per losse app: tot wanneer. */
    private final Map<String, Long> pauzeTot = new HashMap<>();
    private final Set<String> pauzeStreng = new HashSet<>();
    private final Map<String, Long> vrijTot = new HashMap<>();
    private final Map<String, Integer> extraKeer = new HashMap<>();
    private String extraDag = "";

    private static Regels een;
    private SharedPreferences opslag;

    static Regels van(Context c) {
        if (een == null) {
            een = new Regels();
            een.opslag = c.getApplicationContext().getSharedPreferences("schermtijd", Context.MODE_PRIVATE);
            String s = een.opslag.getString("regels", null);
            if (s != null) try {
                een.lees(new JSONObject(s));
            } catch (JSONException e) {
                throw new IllegalStateException("Instellingen onleesbaar", e);
            }
            if (een.reeksBegin.isEmpty()) een.bewaar();
        }
        return een;
    }

    int limiet(String app, LocalDate dag) {
        int[] l = limieten.get(app);
        return l == null ? -1 : l[dag.getDayOfWeek().getValue() > 5 ? 1 : 0];
    }

    /** Geeft true als dit pas morgen ingaat. */
    boolean zetLimiet(String app, int doordeweeks, int weekend) {
        return wijzig(() -> {
            if (doordeweeks < 0 && weekend < 0) limieten.remove(app);
            else limieten.put(app, new int[]{doordeweeks, weekend});
        });
    }

    /** Categorieën plus het programma: alles met een gezamenlijke limiet. */
    private List<Groep> limietGroepen() {
        if (!plan.actief) return groepen;
        List<Groep> l = new ArrayList<>(groepen);
        l.add(plan.groep);
        return l;
    }

    // --- versoepelen gaat morgen in ---

    /**
     * Voert een wijziging uit en bewaart. Maakt die iets losser terwijl traag aan staat, dan wordt dat deel
     * teruggezet en gaat het de volgende ochtend alsnog in. Geeft true als er iets is uitgesteld.
     */
    boolean wijzig(Runnable doe) {
        boolean wasTraag = traag, uitgesteld = false;
        long nu = Tijd.nu();
        List<Groep> oudeGroepen = new ArrayList<>(groepen);
        try {
            Map<String, String> voor = momentopname();
            doe.run();
            Map<String, String> na = momentopname();
            Set<String> wat = new TreeSet<>(voor.keySet());
            wat.addAll(na.keySet());
            for (String w : wat) {
                String oud = voor.get(w), nieuw = na.get(w);
                if (Objects.equals(oud, nieuw)) continue;
                Object[] n = net.get(w);
                boolean vers = n != null && nu - (long) n[1] < 5 * 60_000 && nu >= (long) n[1];
                if (wasTraag && losser(w, oud, nieuw) && !(vers && !losser(w, (String) n[0], nieuw))) {
                    for (Groep g : oudeGroepen) if (w.equals("groep:" + g.id) && !groepen.contains(g)) groepen.add(Math.min(oudeGroepen.indexOf(g), groepen.size()), g);
                    zetToestand(w, oud);
                    morgen.put(w, nieuw == null ? "" : nieuw);
                    morgenOp = ochtend(nu);
                    uitgesteld = true;
                } else {
                    morgen.remove(w);
                    if (!vers) net.put(w, new Object[]{oud, nu});
                }
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        bewaar();
        return uitgesteld;
    }

    /** Vijf uur 's ochtends, minstens vier uur verderop. */
    static long ochtend(long nu) {
        ZoneId z = ZoneId.systemDefault();
        LocalDate d = Teller.datum(nu, z);
        while (true) {
            long t = d.atTime(5, 0).atZone(z).toInstant().toEpochMilli();
            if (t - nu >= 4 * 3_600_000L) return t;
            d = d.plusDays(1);
        }
    }

    void voerUitgesteldeDoor(long nu) {
        if (morgen.isEmpty() || nu < morgenOp) return;
        Map<String, String> l = new LinkedHashMap<>(morgen);
        morgen.clear();
        try {
            for (Map.Entry<String, String> e : l.entrySet()) zetToestand(e.getKey(), e.getValue().isEmpty() ? null : e.getValue());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        bewaar();
    }

    /** Alles wat losser of strenger kan, per onderdeel als tekst. */
    private Map<String, String> momentopname() throws JSONException {
        Map<String, String> m = new HashMap<>();
        for (Map.Entry<String, int[]> e : limieten.entrySet())
            m.put("limiet:" + e.getKey(), new JSONObject().put("limiet", new JSONArray().put(e.getValue()[0]).put(e.getValue()[1])).toString());
        for (Blok b : blokken) m.put("blok:" + b.id, blok(b).toString());
        for (Groep g : groepen) m.put("groep:" + g.id, new JSONObject().put("naam", g.naam).put("apps", new JSONArray(new TreeSet<>(g.apps)))
                .put("limiet", new JSONArray().put(g.limiet[0]).put(g.limiet[1])).toString());
        m.put("instel", new JSONObject().put("extraMin", extraMin).put("extraKeerMax", extraKeerMax).put("traag", traag).toString());
        if (plan.actief) m.put("plan", new JSONObject().put("doel", plan.doel).toString());
        return m;
    }

    private static Set<String> namen(JSONObject o) throws JSONException {
        Set<String> s = new HashSet<>();
        for (int i = 0; i < o.getJSONArray("apps").length(); i++) s.add(o.getJSONArray("apps").getString(i));
        return s;
    }

    private static boolean limietLosser(JSONObject o, JSONObject n) throws JSONException {
        for (int i = 0; i < 2; i++) {
            int a = o.getJSONArray("limiet").getInt(i), b = n == null ? -1 : n.getJSONArray("limiet").getInt(i);
            if (a >= 0 && (b < 0 || b > a)) return true;
        }
        return false;
    }

    private static boolean losser(String wat, String oud, String nieuw) throws JSONException {
        if (oud == null) return false;
        JSONObject o = new JSONObject(oud), n = nieuw == null ? null : new JSONObject(nieuw);
        switch (wat.split(":")[0]) {
            case "limiet": return limietLosser(o, n);
            case "groep":
                boolean heeft = o.getJSONArray("limiet").getInt(0) >= 0 || o.getJSONArray("limiet").getInt(1) >= 0;
                return heeft && (limietLosser(o, n) || !namen(n).containsAll(namen(o)));
            case "blok":
                BitSet uren = leesBlok(o, new Blok()).minuten();
                if (uren.isEmpty()) return false;
                if (n == null || !namen(n).containsAll(namen(o))) return true;
                uren.andNot(leesBlok(n, new Blok()).minuten());
                return !uren.isEmpty();
            case "instel": return n.getInt("extraMin") > o.getInt("extraMin") || n.getInt("extraKeerMax") > o.getInt("extraKeerMax")
                    || o.getBoolean("traag") && !n.getBoolean("traag");
            default: return n == null || n.getInt("doel") > o.getInt("doel");
        }
    }

    private void zetToestand(String wat, String json) throws JSONException {
        JSONObject o = json == null ? null : new JSONObject(json);
        String id = wat.substring(wat.indexOf(':') + 1);
        switch (wat.split(":")[0]) {
            case "limiet":
                if (o == null) limieten.remove(id);
                else limieten.put(id, new int[]{o.getJSONArray("limiet").getInt(0), o.getJSONArray("limiet").getInt(1)});
                return;
            case "groep":
                if (o == null) groepen.removeIf(g -> g.id.equals(id));
                for (Groep g : groepen) if (g.id.equals(id)) {
                    g.naam = o.getString("naam");
                    g.apps = namen(o);
                    g.limiet = new int[]{o.getJSONArray("limiet").getInt(0), o.getJSONArray("limiet").getInt(1)};
                }
                return;
            case "blok":
                if (o == null) {
                    blokken.removeIf(b -> b.id.equals(id));
                    return;
                }
                for (Blok b : blokken) if (b.id.equals(id)) {
                    leesBlok(o, b);
                    return;
                }
                blokken.add(leesBlok(o, new Blok()));
                return;
            case "instel":
                extraMin = o.getInt("extraMin");
                extraKeerMax = o.getInt("extraKeerMax");
                traag = o.getBoolean("traag");
                return;
            default:
                if (o == null) plan.stop();
                else {
                    plan.actief = true;
                    plan.zetDoel(o.getInt("doel"));
                }
        }
    }

    /** Wat er morgenochtend verandert, in gewone woorden. */
    String omschrijf(Context c, String wat) {
        String s = morgen.get(wat), id = wat.substring(wat.indexOf(':') + 1);
        try {
            JSONObject o = s.isEmpty() ? null : new JSONObject(s);
            switch (wat.split(":")[0]) {
                case "limiet": {
                    if (o == null) return Apps.naam(c, id) + ": geen limiet";
                    int a = o.getJSONArray("limiet").getInt(0), b = o.getJSONArray("limiet").getInt(1);
                    return Apps.naam(c, id) + ": " + Tijd.limiet(a) + (a == b ? "" : ", weekend " + Tijd.limiet(b));
                }
                case "groep": for (Groep g : groepen) if (g.id.equals(id)) return "Categorie " + g.naam + (o == null ? " verdwijnt" : " wordt aangepast");
                    return "Categorie";
                case "blok": for (Blok b : blokken) if (b.id.equals(id)) return "Bloktijd " + b.naam + (o == null ? " verdwijnt" : o.getBoolean("aan") ? " wordt aangepast" : " gaat uit");
                    return "Bloktijd";
                case "instel": return "Extra tijd en versoepelen";
                default: return o == null ? "programma stopt" : "doel " + Plan.tijd(o.getInt("doel"));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    // --- time-out ---

    void zetPauze(String app, String naam, long tot, boolean streng) {
        if (tot == 0 && pauzeIsStreng(app, Tijd.nu())) return;
        if (tot == 0) grill.stop(app, Tijd.nu());
        else grill.start(app, naam, Tijd.nu(), tot, streng);
        if (tot == 0) pauzeTot.remove(app);
        else pauzeTot.put(app, tot);
        if (streng) pauzeStreng.add(app); else pauzeStreng.remove(app);
        vrijTot.remove(app);
        bewaar();
    }

    // --- hardcore: de hele telefoon dicht ---

    private static final String HARD = "hardcore";

    void startHardcore(int minuten) {
        long nu = Tijd.nu();
        grill.start(HARD, "Hele telefoon", nu, nu + Math.min(Grill.MAX_MINUTEN, minuten) * 60_000L, true);
        grill.lopend(HARD).hard = true;
        bewaar();
    }

    /** De lopende hardcore time-out of null. Is de klok ver teruggezet, dan telt hij niet: anders blijft de telefoon dicht. */
    Grill.Kook hardcore(long nu) {
        Grill.Kook k = grill.lopend(HARD);
        return k == null || k.eind <= nu || nu < k.start - 60_000 ? null : k;
    }

    void stopHardcore() {
        grill.stop(HARD, Tijd.nu());
        bewaar();
    }

    boolean pauzeIsStreng(String app, long nu) { return pauzeStreng.contains(app) && heeftPauze(app, nu); }

    boolean heeftPauze(String app, long nu) { return pauzeTot.getOrDefault(app, 0L) > nu; }

    /** tot: een moment, Groep.TOT_AAN, of 0 om weer aan te zetten. */
    void zetGroep(Groep g, long tot) { zetGroep(g, tot, false); }

    void zetGroep(Groep g, long tot, boolean streng) {
        if (tot == 0 && g.streng && g.uit(Tijd.nu())) return;
        // Uitzetten zonder eindtijd is geen time-out en ligt dus niet op de grill.
        if (tot == 0 || tot == Groep.TOT_AAN) grill.stop(g.id, Tijd.nu());
        else grill.start(g.id, g.naam, Tijd.nu(), tot, streng);
        g.streng = streng;
        g.uitTot = tot;
        // Een nieuwe time-out gaat meteen in, ook als er nog extra tijd liep.
        if (tot != 0) vrijTot.keySet().removeAll(g.apps);
        bewaar();
    }

    /** Dagen achter elkaar zonder extra tijd, vandaag niet meegeteld. */
    int reeks(LocalDate vandaag) {
        LocalDate begin = reeksBegin.isEmpty() ? vandaag : LocalDate.parse(reeksBegin);
        if (!extraDag.isEmpty() && !LocalDate.parse(extraDag).isBefore(begin)) begin = LocalDate.parse(extraDag).plusDays(1);
        return (int) Math.max(0, ChronoUnit.DAYS.between(begin, vandaag));
    }

    boolean heeftDaglimiet(LocalDate dag) {
        for (String a : limieten.keySet()) if (limiet(a, dag) >= 0) return true;
        for (Groep g : limietGroepen()) if (g.limiet(dag) >= 0) return true;
        return false;
    }

    /** Is het gebruik van die dag binnen alle limieten gebleven? Met een minuut speling voor het afsluiten. */
    boolean binnenLimieten(Map<String, Long> gebruik, LocalDate dag) {
        for (String a : limieten.keySet())
            if (limiet(a, dag) >= 0 && gebruik.getOrDefault(a, 0L) > (limiet(a, dag) + 1) * 60_000L) return false;
        for (Groep g : limietGroepen())
            if (g.limiet(dag) >= 0 && g.gebruikt(gebruik) > (g.limiet(dag) + 1) * 60_000L) return false;
        return true;
    }

    /** Aan het eind van het programma kost extra tijd niets meer. */
    private boolean zacht(String app) { return plan.afbouwen() && plan.groep.apps.contains(app); }

    /** Wat extra tijd voor deze app nu kost. */
    int prijsExtra(String app, long nu) {
        int p = 0;
        Grill.Kook k = heeftPauze(app, nu) ? grill.lopend(app) : null;
        if (k != null) p += k.boete();
        for (Groep g : groepenUit(nu)) if (g.apps.contains(app) && (k = grill.lopend(g.id)) != null) p += k.boete();
        return p > 0 ? p : zacht(app) ? 0 : Grill.BOETE_EXTRA;
    }

    /** Het gerecht van een time-out waar deze app in zit, of null. */
    Grill.Kook kookVan(String app, long nu) {
        Grill.Kook k = heeftPauze(app, nu) ? grill.lopend(app) : null;
        for (Groep g : groepenUit(nu)) if (k == null && g.apps.contains(app)) k = grill.lopend(g.id);
        return k;
    }

    Groep snelGroep() {
        for (Groep g : groepen) if (g.naam.equals(snel)) return g;
        return groepen.isEmpty() ? null : groepen.get(0);
    }

    List<Groep> groepenUit(long nu) {
        List<Groep> l = new ArrayList<>();
        for (Groep g : groepen) if (g.uit(nu)) l.add(g);
        if (alles.uit(nu)) l.add(alles);
        return l;
    }

    /** Heeft deze app een limiet, een time-out of zit hij in een bloktijd die aan staat? */
    boolean heeftRegel(String app) {
        if (limieten.containsKey(app) || heeftPauze(app, Tijd.nu())) return true;
        for (Groep g : groepenUit(Tijd.nu())) if (g.apps.contains(app)) return true;
        for (Groep g : limietGroepen()) if (g.heeftLimiet() && g.apps.contains(app)) return true;
        for (Blok b : blokken) if (b.aan && b.apps.contains(app)) return true;
        return false;
    }

    Set<String> appsMetRegel() {
        Set<String> s = new HashSet<>(limieten.keySet());
        for (Blok b : blokken) if (b.aan) s.addAll(b.apps);
        for (Groep g : groepenUit(Tijd.nu())) s.addAll(g.apps);
        for (Groep g : limietGroepen()) if (g.heeftLimiet()) s.addAll(g.apps);
        for (String a : pauzeTot.keySet()) if (heeftPauze(a, Tijd.nu())) s.add(a);
        return s;
    }

    int extraOver(String app, LocalDate dag) {
        if (!dag.toString().equals(extraDag)) return extraKeerMax;
        return Math.max(0, extraKeerMax - extraKeer.getOrDefault(app, 0));
    }

    boolean geefExtra(String app, long nu, LocalDate dag) {
        if (extraOver(app, dag) <= 0) return false;
        if (!dag.toString().equals(extraDag)) {
            extraKeer.clear();
            extraDag = dag.toString();
        }
        extraKeer.merge(app, 1, Integer::sum);
        vrijTot.put(app, nu + extraMin * 60_000L);
        plan.netGeopend(app, nu);
        if (!zacht(app)) grill.extraGenomen(dag);
        boolean verbrand = heeftPauze(app, nu) && grill.mislukt(app);
        for (Groep g : groepenUit(nu)) if (g.apps.contains(app)) verbrand |= grill.mislukt(g.id);
        if (!verbrand && !zacht(app)) grill.boeteExtra();
        bewaar();
        return true;
    }

    /** Hoe staat een app er nu voor? */
    static class Status {
        static final long ONBEPERKT = Long.MAX_VALUE;
        long gebruikt;
        /** Krapste daglimiet in ms (of -1), wat daarvan gebruikt is, en van welke categorie (null = eigen limiet). */
        long limiet = -1, limietGebruikt;
        String limietVan;
        /** Strenge time-out: extra tijd telt niet. */
        boolean streng;
        /** Het blok dat nu loopt (of null) en wanneer alle aansluitende blokken voorbij zijn. */
        Blok blok;
        long blokTot;
        /** Loopt er een time-out: tot wanneer, en van welke categorie (null = alleen deze app). */
        long pauzeTot;
        String pauzeVan;
        /** Eerstvolgende blok binnen 24 uur. */
        Blok straks;
        long straksVan;
        boolean extra, geblokkeerd;
        /** Tijd tot de app dichtgaat als je hem blijft gebruiken. */
        long over = ONBEPERKT;

        /** Einde van bloktijd en time-out samen; 0 = geen van beide. */
        long dichtTot() { return Math.max(blokTot, pauzeTot); }

        boolean limietOp() { return limiet >= 0 && limietGebruikt >= limiet; }
    }

    Status status(String app, long gebruikt, long nu, ZoneId z) {
        return status(app, Collections.singletonMap(app, gebruikt), nu, z);
    }

    Status status(String app, Map<String, Long> gebruik, long nu, ZoneId z) {
        Status s = new Status();
        LocalDate dag = Teller.datum(nu, z);
        s.gebruikt = s.limietGebruikt = gebruik.getOrDefault(app, 0L);
        int min = limiet(app, dag);
        if (min >= 0) {
            s.limiet = min * 60_000L;
            s.over = Math.max(0, s.limiet - s.gebruikt);
        }
        for (Groep g : limietGroepen()) {
            int m = g.limiet(dag);
            if (m < 0 || !g.apps.contains(app)) continue;
            long samen = g.gebruikt(gebruik), over = Math.max(0, m * 60_000L - samen);
            if (over < s.over) {
                s.limiet = m * 60_000L;
                s.limietGebruikt = samen;
                s.limietVan = g.naam;
                s.over = over;
            }
        }
        for (Blok b : blokken) {
            if (!b.apps.contains(app)) continue;
            for (int d = -1; d <= 1; d++) {
                long[] p = b.opDag(dag.plusDays(d), z);
                if (p == null || p[1] <= nu) continue;
                if (p[0] <= nu) {
                    if (s.blok == null || p[1] > s.blokTot) { s.blok = b; s.blokTot = p[1]; }
                } else if (p[0] - nu < 86_400_000L && (s.straks == null || p[0] < s.straksVan)) {
                    s.straks = b;
                    s.straksVan = p[0];
                }
            }
        }
        if (heeftPauze(app, nu)) s.pauzeTot = pauzeTot.get(app);
        s.streng = pauzeIsStreng(app, nu);
        for (Groep g : groepenUit(nu)) if (g.streng && g.apps.contains(app)) s.streng = true;
        for (Groep g : groepenUit(nu))
            if (g.apps.contains(app) && g.uitTot > s.pauzeTot) {
                s.pauzeTot = g.uitTot;
                s.pauzeVan = g.naam;
            }
        if (s.blok != null || s.pauzeTot > 0) s.over = 0;
        else if (s.straks != null) s.over = Math.min(s.over, s.straksVan - nu);

        long vrij = vrijTot.getOrDefault(app, 0L);
        // Bovengrens: na het terugzetten van de klok mag extra tijd niet uren duren.
        if (!s.streng && s.over < vrij - nu && vrij - nu <= extraMin * 60_000L) {
            s.extra = true;
            s.over = vrij - nu;
        }
        s.geblokkeerd = s.over <= 0;
        return s;
    }

    // --- opslag ---

    void bewaar() {
        if (reeksBegin.isEmpty() && !appsMetRegel().isEmpty()) reeksBegin = Tijd.vandaag().toString();
        if (opslag == null) return;
        opslag.edit().putString("regels", schrijf().toString()).apply();
        WaakService.kijkNu();
    }

    JSONObject schrijf() {
        try {
            JSONObject o = new JSONObject(), l = new JSONObject(), v = new JSONObject(), k = new JSONObject();
            for (Map.Entry<String, int[]> e : limieten.entrySet())
                l.put(e.getKey(), new JSONArray().put(e.getValue()[0]).put(e.getValue()[1]));
            JSONArray bl = new JSONArray();
            for (Blok b : blokken)
                bl.put(blok(b));
            for (Map.Entry<String, Long> e : vrijTot.entrySet()) v.put(e.getKey(), e.getValue());
            for (Map.Entry<String, Integer> e : extraKeer.entrySet()) k.put(e.getKey(), e.getValue());
            JSONArray gr = new JSONArray();
            for (Groep g : groepen) gr.put(groep(g));
            JSONObject pz = new JSONObject();
            for (Map.Entry<String, Long> e : pauzeTot.entrySet()) pz.put(e.getKey(), e.getValue());
            o.put("pauzeStreng", new JSONArray(pauzeStreng)).put("extraMin", extraMin).put("extraKeerMax", extraKeerMax)
                    .put("waarschuwMin", waarschuwMin).put("pin", pin).put("snel", snel).put("reeksBegin", reeksBegin);
            o.put("grill", grill.schrijf()).put("plan", plan.schrijf()).put("traag", traag).put("morgen", new JSONObject(morgen)).put("morgenOp", morgenOp);
            o.put("groepen", gr).put("alles", groep(alles)).put("pauzeTot", pz);
            return o.put("limieten", l).put("blokken", bl).put("vrijTot", v).put("extraKeer", k).put("extraDag", extraDag);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JSONObject blok(Blok b) throws JSONException {
        return new JSONObject().put("id", b.id).put("naam", b.naam).put("aan", b.aan).put("dagen", b.dagen)
                .put("van", b.van).put("tot", b.tot).put("apps", new JSONArray(new TreeSet<>(b.apps)));
    }

    private static Blok leesBlok(JSONObject j, Blok b) throws JSONException {
        b.id = j.optString("id", b.id);
        b.naam = j.getString("naam");
        b.aan = j.getBoolean("aan");
        b.dagen = j.getInt("dagen");
        b.van = j.getInt("van");
        b.tot = j.getInt("tot");
        b.apps = namen(j);
        return b;
    }

    private static JSONObject groep(Groep g) throws JSONException {
        return new JSONObject().put("id", g.id).put("naam", g.naam).put("uitTot", g.uitTot).put("apps", new JSONArray(g.apps))
                .put("streng", g.streng).put("limiet", new JSONArray().put(g.limiet[0]).put(g.limiet[1]));
    }

    private static Groep leesGroep(JSONObject j, Groep g) throws JSONException {
        g.id = j.optString("id", g.id);
        g.naam = j.getString("naam");
        g.uitTot = j.getLong("uitTot");
        g.streng = j.optBoolean("streng");
        if (j.has("limiet")) g.limiet = new int[]{j.getJSONArray("limiet").getInt(0), j.getJSONArray("limiet").getInt(1)};
        for (int n = 0; n < j.getJSONArray("apps").length(); n++) g.apps.add(j.getJSONArray("apps").getString(n));
        return g;
    }

    void lees(JSONObject o) throws JSONException {
        JSONObject l = o.getJSONObject("limieten"), v = o.getJSONObject("vrijTot"), k = o.getJSONObject("extraKeer");
        for (Iterator<String> i = l.keys(); i.hasNext(); ) {
            String a = i.next();
            limieten.put(a, new int[]{l.getJSONArray(a).getInt(0), l.getJSONArray(a).getInt(1)});
        }
        for (Iterator<String> i = v.keys(); i.hasNext(); ) { String a = i.next(); vrijTot.put(a, v.getLong(a)); }
        for (Iterator<String> i = k.keys(); i.hasNext(); ) { String a = i.next(); extraKeer.put(a, k.getInt(a)); }
        extraDag = o.getString("extraDag");
        // Vanaf 2.0
        extraMin = o.optInt("extraMin", extraMin);
        extraKeerMax = o.optInt("extraKeerMax", extraKeerMax);
        waarschuwMin = o.optInt("waarschuwMin", waarschuwMin);
        pin = o.optString("pin");
        snel = o.optString("snel");
        reeksBegin = o.optString("reeksBegin");
        JSONArray ps = o.optJSONArray("pauzeStreng");
        for (int i = 0; ps != null && i < ps.length(); i++) pauzeStreng.add(ps.getString(i));
        // Vanaf 2.3
        if (o.has("grill")) grill.lees(o.getJSONObject("grill"));
        // Vanaf 2.8
        if (o.has("plan")) {
            plan.lees(o.getJSONObject("plan"));
            traag = o.getBoolean("traag");
            morgenOp = o.getLong("morgenOp");
            JSONObject m = o.getJSONObject("morgen");
            for (Iterator<String> i = m.keys(); i.hasNext(); ) { String w = i.next(); morgen.put(w, m.getString(w)); }
        }
        // Vanaf 1.1; ontbreekt in instellingen van 1.0.
        if (o.has("groepen")) {
            for (int i = 0; i < o.getJSONArray("groepen").length(); i++)
                groepen.add(leesGroep(o.getJSONArray("groepen").getJSONObject(i), new Groep()));
            leesGroep(o.getJSONObject("alles"), alles);
            JSONObject pz = o.getJSONObject("pauzeTot");
            for (Iterator<String> i = pz.keys(); i.hasNext(); ) { String a = i.next(); pauzeTot.put(a, pz.getLong(a)); }
        }
        JSONArray bl = o.getJSONArray("blokken");
        for (int i = 0; i < bl.length(); i++) blokken.add(leesBlok(bl.getJSONObject(i), new Blok()));
    }
}
