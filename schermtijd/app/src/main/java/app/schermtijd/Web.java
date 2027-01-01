package app.schermtijd;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Websites. Een zelf toegevoegde site telt als app met id "web:" + adres; de site van een app die op de
 * telefoon staat telt als die app zelf, zodat limieten en bloktijden voor allebei gelden.
 */
class Web {
    static final String VOOR = "web:";
    /** Hiernaartoe gaat de browser als een site dicht is. */
    static final String VEILIG = "www.google.com";
    private static final Pattern ADRES = Pattern.compile("(?:[a-z]+://)?([\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+)*\\.[\\p{L}][\\p{L}\\p{N}-]+)\\.?(?:[:/?#].*)?");
    private static final Map<String, String> VAN_APP = new HashMap<>();
    static {
        String[] p = {"instagram.com", "com.instagram.android", "facebook.com", "com.facebook.katana", "fb.com", "com.facebook.katana",
                "messenger.com", "com.facebook.orca", "tiktok.com", "com.zhiliaoapp.musically", "youtube.com", "com.google.android.youtube",
                "youtu.be", "com.google.android.youtube", "music.youtube.com", "com.google.android.apps.youtube.music",
                "x.com", "com.twitter.android", "twitter.com", "com.twitter.android", "reddit.com", "com.reddit.frontpage",
                "snapchat.com", "com.snapchat.android", "pinterest.com", "com.pinterest", "linkedin.com", "com.linkedin.android",
                "web.whatsapp.com", "com.whatsapp", "netflix.com", "com.netflix.mediaclient", "twitch.tv", "tv.twitch.android.app",
                "discord.com", "com.discord", "threads.net", "com.instagram.barcelona", "threads.com", "com.instagram.barcelona",
                "web.telegram.org", "org.telegram.messenger"};
        for (int i = 0; i < p.length; i += 2) VAN_APP.put(p[i], p[i + 1]);
    }

    /** Per dag: tijd per site, en hoeveel daarvan bij welke browser af gaat (anders telt het dubbel). */
    private static class Dag { final Map<String, Long> site = new HashMap<>(), af = new HashMap<>(); }

    private static TreeMap<String, Dag> dagen;
    private static SharedPreferences opslag;
    /** Wat er nu in de browser staat. Alleen op de hoofdthread. */
    private static String browser, id, host;
    private static long laatst;

    static boolean is(String id) { return id.startsWith(VOOR); }

    /** Het adres zonder www, of null als de tekst geen adres is. */
    static String host(CharSequence tekst) {
        if (tekst == null) return null;
        Matcher m = ADRES.matcher(tekst.toString().replaceAll("\\p{Cf}", "").trim().toLowerCase(Locale.ROOT));
        if (!m.matches()) return null;
        String h = m.group(1);
        for (String v : new String[]{"www.", "m."})
            if (h.startsWith(v) && h.indexOf('.', v.length()) > 0) h = h.substring(v.length());
        return h;
    }

    /** De app die bij een adres hoort, ook voor subdomeinen, of null. */
    static String appVan(Context c, String h) {
        for (String d = h; d.contains("."); d = d.substring(d.indexOf('.') + 1)) {
            String a = VAN_APP.get(d);
            if (a != null) return Apps.geinstalleerd(c, a) ? a : null;
        }
        return null;
    }

    static String id(Context c, String h) {
        Set<String> sites = Regels.van(c).sites;
        for (String d = h; d.contains("."); d = d.substring(d.indexOf('.') + 1)) if (sites.contains(d)) return VOOR + d;
        return appVan(c, h);
    }

    /** De browser toont dit adres; h = null voor een leeg tabblad. Geeft of er iets veranderd is. */
    static boolean gezien(Context c, String b, String h) {
        String nieuw = h == null ? null : id(c, h);
        boolean anders = !b.equals(browser) || !java.util.Objects.equals(nieuw, id);
        if (anders && laatst > 0) tel(Tijd.nu());
        if (anders) laatst = Tijd.nu();
        browser = b;
        id = nieuw;
        host = h;
        return anders;
    }

    /** Het id van de site die nu in beeld is, of null. */
    static String open(Set<String> inBeeld) { return browser != null && inBeeld.contains(browser) ? id : null; }

    static String browser() { return browser; }

    static String host() { return host; }

    /** Bij elke controle: telt de tijd sinds de vorige als de browser nog open is. */
    static void tik(Set<String> inBeeld) {
        if (open(inBeeld) == null) laatst = 0;
        else tel(Tijd.nu());
    }

    private static synchronized void tel(long nu) {
        long ms = nu - laatst;
        if (laatst > 0 && id != null && dagen != null && ms > 0 && ms <= 61_000) {
            Dag d = dagen.computeIfAbsent(Tijd.vandaag().toString(), k -> new Dag());
            d.site.merge(id, ms, Long::sum);
            d.af.merge(browser, ms, Long::sum);
        }
        laatst = nu;
    }

    /** Scherm uit: niet verder tellen. */
    static void stop() {
        laatst = 0;
        bewaar();
    }

    /** Verwerkt de sites van een dag in het gebruik per app. */
    static synchronized void voegToe(Map<String, Long> gebruik, LocalDate dag) {
        Dag d = dagen == null ? null : dagen.get(dag.toString());
        if (d == null) return;
        for (Map.Entry<String, Long> e : d.af.entrySet())
            gebruik.computeIfPresent(e.getKey(), (k, v) -> Math.max(0, v - e.getValue()));
        for (Map.Entry<String, Long> e : d.site.entrySet()) gebruik.merge(e.getKey(), e.getValue(), Long::sum);
    }

    static synchronized void laad(Context c) {
        if (dagen != null) return;
        opslag = c.getApplicationContext().getSharedPreferences("web", Context.MODE_PRIVATE);
        dagen = new TreeMap<>();
        try {
            JSONObject o = new JSONObject(opslag.getString("dagen", "{}"));
            for (Iterator<String> i = o.keys(); i.hasNext(); ) {
                String dag = i.next();
                Dag d = new Dag();
                lees(o.getJSONObject(dag).getJSONObject("site"), d.site);
                lees(o.getJSONObject(dag).getJSONObject("af"), d.af);
                dagen.put(dag, d);
            }
        } catch (JSONException e) {
            Log.e("Schermtijd", "Tijd per website onleesbaar", e);
        }
    }

    private static void lees(JSONObject o, Map<String, Long> in) throws JSONException {
        for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); in.put(k, o.getLong(k)); }
    }

    static synchronized void bewaar() {
        if (dagen == null || dagen.isEmpty()) return;
        while (dagen.size() > 8) dagen.pollFirstEntry();
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, Dag> e : dagen.entrySet())
                o.put(e.getKey(), new JSONObject().put("site", new JSONObject(e.getValue().site)).put("af", new JSONObject(e.getValue().af)));
            opslag.edit().putString("dagen", o.toString()).apply();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}
