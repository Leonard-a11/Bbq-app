package app.schermtijd;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;

@RunWith(RobolectricTestRunner.class)
public class RegelsTest {
    static final long MIN = 60_000;
    final Regels r = new Regels();

    // 2026-03-02 is een maandag
    Regels.Status op(String tijd, long gebruiktMin) {
        return r.status("a", gebruiktMin * MIN, TellerTest.op(tijd), TellerTest.Z);
    }

    Blok nacht() {
        Blok b = new Blok();
        b.naam = "Nachtrust";
        b.dagen = 0b0011111;
        b.apps.add("a");
        r.blokken.add(b);
        return b;
    }

    @Test public void limietPerDagsoort() {
        r.zetLimiet("a", 30, -1);
        assertEquals(10 * MIN, op("2026-03-02T12:00", 20).over);
        assertFalse(op("2026-03-02T12:00", 29).geblokkeerd);
        assertTrue(op("2026-03-02T12:00", 30).geblokkeerd);
        assertEquals(Regels.Status.ONBEPERKT, op("2026-03-07T12:00", 300).over);
    }

    @Test public void nulIsHeleDagDicht() {
        r.zetLimiet("a", 0, 0);
        assertTrue(op("2026-03-02T12:00", 0).geblokkeerd);
    }

    @Test public void blokOverMiddernacht() {
        nacht();
        assertFalse(op("2026-03-02T21:59", 0).geblokkeerd);
        assertEquals(MIN, op("2026-03-02T21:59", 0).over);
        assertTrue(op("2026-03-02T22:00", 0).geblokkeerd);
        assertTrue(op("2026-03-03T06:59", 0).geblokkeerd);
        assertEquals(TellerTest.op("2026-03-03T07:00"), op("2026-03-03T06:59", 0).blokTot);
        assertFalse(op("2026-03-03T07:00", 0).geblokkeerd);
        // begint op vrijdag, dus zaterdagochtend nog dicht; zaterdagavond en maandagochtend niet
        assertTrue(op("2026-03-07T06:00", 0).geblokkeerd);
        assertFalse(op("2026-03-07T23:00", 0).geblokkeerd);
        assertFalse(op("2026-03-02T06:00", 0).geblokkeerd);
    }

    @Test public void uitgezetBlokEnAndereAppDoenNiets() {
        nacht().aan = false;
        assertFalse(op("2026-03-02T23:00", 0).geblokkeerd);
        r.blokken.get(0).aan = true;
        assertFalse(r.status("b", 0, TellerTest.op("2026-03-02T23:00"), TellerTest.Z).geblokkeerd);
    }

    @Test public void extraTijdDrieKeer() {
        r.zetLimiet("a", 30, 30);
        nacht();
        LocalDate d = LocalDate.of(2026, 3, 2);
        long nu = TellerTest.op("2026-03-02T22:30");
        for (int i = 0; i < 3; i++) assertTrue(r.geefExtra("a", nu, d));
        assertFalse(r.geefExtra("a", nu, d));
        assertFalse(op("2026-03-02T22:34", 90).geblokkeerd);
        assertTrue(op("2026-03-02T22:35", 90).geblokkeerd);
        assertEquals(3, r.extraOver("a", d.plusDays(1)));
        // klok teruggezet: extra tijd geldt niet urenlang
        r.limieten.put("a", new int[]{0, 0});
        assertTrue(op("2026-03-02T15:00", 90).geblokkeerd);
    }

    @Test public void bewaartAlles() throws Exception {
        r.zetLimiet("a", 45, -1);
        nacht().van = 21 * 60;
        r.geefExtra("a", 1000, LocalDate.of(2026, 3, 2));
        Regels k = new Regels();
        k.lees(new JSONObject(r.schrijf().toString()));
        assertEquals(r.schrijf().toString(), k.schrijf().toString());
        assertEquals("21:00 – 07:00", k.blokken.get(0).tijden());
        assertTrue(k.blokken.get(0).apps.contains("a"));
    }

    @Test public void leestInstellingenVanVersie10() throws Exception {
        r.zetLimiet("a", 45, 60);
        JSONObject oud = r.schrijf();
        oud.remove("groepen");
        oud.remove("alles");
        oud.remove("pauzeTot");
        Regels k = new Regels();
        k.lees(oud);
        assertEquals(45, k.limieten.get("a")[0]);
        assertEquals("Alle apps", k.alles.naam);
    }

    @Test public void timeoutHeftExtraTijdOp() throws Exception {
        long nu = TellerTest.op("2026-03-02T12:00");
        r.geefExtra("a", nu, LocalDate.of(2026, 3, 2));
        Groep g = new Groep();
        g.naam = "Socials";
        g.apps.add("a");
        r.groepen.add(g);
        r.zetGroep(g, nu + 30 * MIN);
        assertTrue(op("2026-03-02T12:01", 0).geblokkeerd);
        Regels k = new Regels();
        k.lees(new JSONObject(r.schrijf().toString()));
        assertEquals(r.schrijf().toString(), k.schrijf().toString());
        assertTrue(k.status("a", 0, nu, TellerTest.Z).geblokkeerd);
        assertFalse(op("2026-03-02T12:30", 0).geblokkeerd);
        r.zetGroep(g, Groep.TOT_AAN);
        assertEquals("uit", Tijd.stand(op("2026-03-05T12:30", 0), TellerTest.Z));
    }

    @Test public void gezamenlijkeLimiet() {
        Groep g = new Groep();
        g.naam = "Socials";
        g.apps.add("a");
        g.apps.add("b");
        g.limiet = new int[]{60, -1};
        r.groepen.add(g);
        r.zetLimiet("a", 45, 45);
        java.util.Map<String, Long> m = new java.util.HashMap<>();
        m.put("a", 10 * MIN);
        m.put("b", 40 * MIN);
        long nu = TellerTest.op("2026-03-02T12:00");
        Regels.Status s = r.status("a", m, nu, TellerTest.Z);
        assertEquals(10 * MIN, s.over);
        assertEquals("Socials", s.limietVan);
        m.put("b", 5 * MIN);
        s = r.status("a", m, nu, TellerTest.Z);
        assertEquals("eigen limiet is krapper", 35 * MIN, s.over);
        assertNull(s.limietVan);
        m.put("b", 50 * MIN);
        assertTrue(r.status("b", m, nu, TellerTest.Z).geblokkeerd);
        assertFalse("weekend vrij", r.status("b", m, TellerTest.op("2026-03-07T12:00"), TellerTest.Z).geblokkeerd);
    }

    @Test public void reeksZonderExtraTijd() throws Exception {
        LocalDate d = Tijd.vandaag();
        r.zetLimiet("a", 30, 30);
        assertEquals(0, r.reeks(d));
        assertEquals(4, r.reeks(d.plusDays(4)));
        r.geefExtra("a", 0, d.plusDays(4));
        assertEquals(0, r.reeks(d.plusDays(4)));
        assertEquals(2, r.reeks(d.plusDays(7)));
    }

    @Test public void teksten() {
        assertEquals("30 min", Tijd.over(29 * MIN + 1));
        assertEquals("40 sec", Tijd.over(39_500));
        assertEquals("1 u 5 min", Tijd.duur(65 * MIN));
        assertEquals("2 u", Tijd.duur(120 * MIN));
    }
}
