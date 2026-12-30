package app.schermtijd;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Alle ingestelde limieten en bloktijden, plus de extra tijd van vandaag. */
class Regels {
    static final int EXTRA_MIN = 5, EXTRA_KEER = 3;

    /** Minuten per dag: [ma t/m vr, za en zo]; -1 = geen limiet. */
    final Map<String, int[]> limieten = new HashMap<>();
    final List<Blok> blokken = new ArrayList<>();
    final List<Groep> groepen = new ArrayList<>();
    /** "Alles tegelijk"; de apps worden bij het starten van een time-out vastgelegd. */
    final Groep alles = new Groep();
    { alles.naam = "Alle apps"; }
    /** Time-out per losse app: tot wanneer. */
    private final Map<String, Long> pauzeTot = new HashMap<>();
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
        }
        return een;
    }

    int limiet(String app, LocalDate dag) {
        int[] l = limieten.get(app);
        return l == null ? -1 : l[dag.getDayOfWeek().getValue() > 5 ? 1 : 0];
    }

    void zetLimiet(String app, int doordeweeks, int weekend) {
        if (doordeweeks < 0 && weekend < 0) limieten.remove(app);
        else limieten.put(app, new int[]{doordeweeks, weekend});
        bewaar();
    }

    // --- time-out ---

    void zetPauze(String app, long tot) {
        if (tot == 0) pauzeTot.remove(app);
        else pauzeTot.put(app, tot);
        vrijTot.remove(app);
        bewaar();
    }

    boolean heeftPauze(String app, long nu) { return pauzeTot.getOrDefault(app, 0L) > nu; }

    /** tot: een moment, Groep.TOT_AAN, of 0 om weer aan te zetten. */
    void zetGroep(Groep g, long tot) {
        g.uitTot = tot;
        // Een nieuwe time-out gaat meteen in, ook als er nog extra tijd liep.
        if (tot != 0) vrijTot.keySet().removeAll(g.apps);
        bewaar();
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
        for (Blok b : blokken) if (b.aan && b.apps.contains(app)) return true;
        return false;
    }

    Set<String> appsMetRegel() {
        Set<String> s = new HashSet<>(limieten.keySet());
        for (Blok b : blokken) if (b.aan) s.addAll(b.apps);
        for (Groep g : groepenUit(Tijd.nu())) s.addAll(g.apps);
        for (String a : pauzeTot.keySet()) if (heeftPauze(a, Tijd.nu())) s.add(a);
        return s;
    }

    int extraOver(String app, LocalDate dag) {
        if (!dag.toString().equals(extraDag)) return EXTRA_KEER;
        return EXTRA_KEER - extraKeer.getOrDefault(app, 0);
    }

    boolean geefExtra(String app, long nu, LocalDate dag) {
        if (extraOver(app, dag) <= 0) return false;
        if (!dag.toString().equals(extraDag)) {
            extraKeer.clear();
            extraDag = dag.toString();
        }
        extraKeer.merge(app, 1, Integer::sum);
        vrijTot.put(app, nu + EXTRA_MIN * 60_000L);
        bewaar();
        return true;
    }

    /** Hoe staat een app er nu voor? */
    static class Status {
        static final long ONBEPERKT = Long.MAX_VALUE;
        long gebruikt;
        /** Daglimiet in ms, of -1. */
        long limiet = -1;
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

        boolean limietOp() { return limiet >= 0 && gebruikt >= limiet; }
    }

    Status status(String app, long gebruikt, long nu, ZoneId z) {
        Status s = new Status();
        LocalDate dag = Teller.datum(nu, z);
        s.gebruikt = gebruikt;
        int min = limiet(app, dag);
        if (min >= 0) {
            s.limiet = min * 60_000L;
            s.over = Math.max(0, s.limiet - gebruikt);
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
        for (Groep g : groepenUit(nu))
            if (g.apps.contains(app) && g.uitTot > s.pauzeTot) {
                s.pauzeTot = g.uitTot;
                s.pauzeVan = g.naam;
            }
        if (s.blok != null || s.pauzeTot > 0) s.over = 0;
        else if (s.straks != null) s.over = Math.min(s.over, s.straksVan - nu);

        long vrij = vrijTot.getOrDefault(app, 0L);
        // Bovengrens: na het terugzetten van de klok mag extra tijd niet uren duren.
        if (s.over < vrij - nu && vrij - nu <= EXTRA_MIN * 60_000L) {
            s.extra = true;
            s.over = vrij - nu;
        }
        s.geblokkeerd = s.over <= 0;
        return s;
    }

    // --- opslag ---

    void bewaar() {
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
                bl.put(new JSONObject().put("naam", b.naam).put("aan", b.aan).put("dagen", b.dagen)
                        .put("van", b.van).put("tot", b.tot).put("apps", new JSONArray(b.apps)));
            for (Map.Entry<String, Long> e : vrijTot.entrySet()) v.put(e.getKey(), e.getValue());
            for (Map.Entry<String, Integer> e : extraKeer.entrySet()) k.put(e.getKey(), e.getValue());
            JSONArray gr = new JSONArray();
            for (Groep g : groepen) gr.put(groep(g));
            JSONObject pz = new JSONObject();
            for (Map.Entry<String, Long> e : pauzeTot.entrySet()) pz.put(e.getKey(), e.getValue());
            o.put("groepen", gr).put("alles", groep(alles)).put("pauzeTot", pz);
            return o.put("limieten", l).put("blokken", bl).put("vrijTot", v).put("extraKeer", k).put("extraDag", extraDag);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JSONObject groep(Groep g) throws JSONException {
        return new JSONObject().put("naam", g.naam).put("uitTot", g.uitTot).put("apps", new JSONArray(g.apps));
    }

    private static Groep leesGroep(JSONObject j, Groep g) throws JSONException {
        g.naam = j.getString("naam");
        g.uitTot = j.getLong("uitTot");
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
        // Vanaf 1.1; ontbreekt in instellingen van 1.0.
        if (o.has("groepen")) {
            for (int i = 0; i < o.getJSONArray("groepen").length(); i++)
                groepen.add(leesGroep(o.getJSONArray("groepen").getJSONObject(i), new Groep()));
            leesGroep(o.getJSONObject("alles"), alles);
            JSONObject pz = o.getJSONObject("pauzeTot");
            for (Iterator<String> i = pz.keys(); i.hasNext(); ) { String a = i.next(); pauzeTot.put(a, pz.getLong(a)); }
        }
        JSONArray bl = o.getJSONArray("blokken");
        for (int i = 0; i < bl.length(); i++) {
            JSONObject j = bl.getJSONObject(i);
            Blok b = new Blok();
            b.naam = j.getString("naam");
            b.aan = j.getBoolean("aan");
            b.dagen = j.getInt("dagen");
            b.van = j.getInt("van");
            b.tot = j.getInt("tot");
            JSONArray a = j.getJSONArray("apps");
            for (int n = 0; n < a.length(); n++) b.apps.add(a.getString(n));
            blokken.add(b);
        }
    }
}
