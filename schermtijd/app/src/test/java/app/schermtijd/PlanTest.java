package app.schermtijd;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

@RunWith(RobolectricTestRunner.class)
public class PlanTest {
    static final LocalDate DAG = LocalDate.of(2026, 3, 4);
    static final long MIN = 60_000;
    final Regels r = new Regels();
    final Plan p = r.plan;
    LocalDate vandaag = DAG;
    final List<Integer> gebruik = new ArrayList<>();

    void start(int doel) { p.start(Collections.singleton("a"), doel, "ik me verveel", "lees ik", DAG); }

    /** Laat een dag voorbijgaan met zoveel minuten gebruik. */
    String dag(int min) {
        gebruik.add(min);
        vandaag = vandaag.plusDays(1);
        List<Map<String, Long>> week = new ArrayList<>();
        for (int i = 6; i >= 1; i--) week.add(i > gebruik.size() ? Collections.emptyMap() : Collections.singletonMap("a", gebruik.get(gebruik.size() - i) * MIN));
        week.add(Collections.emptyMap());
        assertTrue(p.moetVerwerken(vandaag));
        List<String> l = p.verwerk(week, vandaag);
        assertFalse(p.moetVerwerken(vandaag));
        return l.isEmpty() ? null : l.get(0);
    }

    String week(int min) {
        for (int i = 0; i < 6; i++) assertNull(dag(min));
        return dag(min);
    }

    @Test public void meetZaktEnIsKlaar() {
        start(30);
        assertEquals("meetweek blokkeert niet", -1, p.limiet());
        assertFalse(r.heeftRegel("a"));
        assertEquals("Week 1 zit erop. Je limiet wordt 1 u 30 min.", week(100));
        assertEquals(100, p.begin);
        int[] verwacht = {90, 80, 70, 60, 50, 40, 30};
        for (int i = 0; i < 7; i++) {
            assertEquals(verwacht[i], p.limiet());
            assertTrue(r.heeftRegel("a"));
            assertEquals(i >= 5, p.afbouwen());
            String s = week(verwacht[i]);
            if (i == 6) assertEquals("Je hebt het programma gehaald!", s);
        }
        assertEquals(Plan.KLAAR, p.stap);
        assertEquals((10 + 20 + 30 + 40 + 50 + 60 + 70) * 7, p.gewonnen());
        assertFalse(p.moetVerwerken(vandaag.plusDays(1)));
    }

    @Test public void slechteWeekBlijftStaan() {
        start(30);
        week(100);
        for (int i = 0; i < 3; i++) dag(50);
        for (int i = 0; i < 3; i++) dag(150);
        assertEquals("Nog een week op 1 u 30 min. Geeft niet, het gaat om de lijn.", dag(150).replace("Week 2 zit erop. ", ""));
        assertEquals(90, p.limiet());
        for (int i = 0; i < 4; i++) dag(50);
        for (int i = 0; i < 3; i++) dag(150);
        assertEquals("4 van 7 is genoeg", 80, p.limiet());
    }

    @Test public void alOnderHetDoel() {
        start(60);
        week(20);
        assertEquals(60, p.limiet());
        assertEquals(0, p.gewonnen());
    }

    @Test public void vraagtEenKeerPerBezoek() {
        start(30);
        long nu = DAG.atTime(20, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertFalse(p.vraag("b", nu));
        assertTrue(p.vraag("a", nu));
        for (int i = 2; i < 120; i += 2) assertFalse(p.vraag("a", nu + i * 1000));
        assertFalse("heel even weg", p.vraag("a", nu + 130_000));
        assertTrue("opnieuw geopend", p.vraag("a", nu + 150_000));
        p.stap = Plan.AFBOUW;
        assertFalse("afbouwen: een keer per dag", p.vraag("a", nu + 90 * MIN));
        assertTrue(p.vraag("a", nu + 1440 * MIN));
        p.antwoord(0, nu);
        p.antwoord(0, nu);
        p.antwoord(2, nu - 720 * MIN);
        assertEquals("verveling, vooral 's avonds", p.waarom());
    }

    @Test public void afbouwenKostGeenKolen() {
        start(0);
        p.stap = Plan.AFBOUW;
        p.zetLimiet();
        assertEquals(0, r.prijsExtra("a", Tijd.nu()));
        assertTrue(r.geefExtra("a", Tijd.nu(), Tijd.vandaag()));
        assertEquals(0, r.grill.saldo);
        assertFalse(r.grill.extraOp(Tijd.vandaag()));
    }

    // --- versoepelen gaat morgen in ---

    void morgen() { r.voerUitgesteldeDoor(Regels.ochtend(Tijd.nu())); }

    /** Alsof de laatste wijziging lang geleden was. */
    void later() { Tijd.verschuiving += 6 * MIN; }

    @Test public void limietVerhogenPasMorgen() throws Exception {
        assertFalse(r.zetLimiet("a", 30, 30));
        r.traag = true;
        later();
        assertFalse("strenger meteen", r.zetLimiet("a", 20, 20));
        assertEquals(20, r.limieten.get("a")[0]);
        assertFalse("vergissing mag terug", r.zetLimiet("a", 30, 30));
        assertTrue("maar niet verder", r.zetLimiet("a", 40, 40));
        later();
        assertTrue(r.zetLimiet("a", -1, -1));
        assertEquals(30, r.limieten.get("a")[0]);
        r.voerUitgesteldeDoor(Tijd.nu() + 3 * 60 * MIN);
        assertTrue("niet dezelfde avond", r.limieten.containsKey("a"));
        Regels k = new Regels();
        k.lees(new JSONObject(r.schrijf().toString()));
        k.voerUitgesteldeDoor(Regels.ochtend(Tijd.nu()));
        assertFalse(k.limieten.containsKey("a"));
        assertTrue(k.morgen.isEmpty());
        // alsnog strenger: het verhogen vervalt
        r.zetLimiet("a", 10, 10);
        morgen();
        assertEquals(10, r.limieten.get("a")[0]);
    }

    @Test public void blokEnCategoriePasMorgenLosser() {
        Blok b = new Blok();
        b.apps.add("a");
        r.blokken.add(b);
        Groep g = new Groep();
        g.naam = "Socials";
        g.apps = new HashSet<>(java.util.Arrays.asList("a", "b"));
        g.limiet = new int[]{60, 60};
        r.groepen.add(g);
        r.traag = true;
        assertTrue(r.wijzig(() -> b.aan = false));
        assertTrue(b.aan);
        assertFalse("langer dicht mag", r.wijzig(() -> b.van = 21 * 60));
        later();
        assertTrue("korter niet", r.wijzig(() -> b.tot = 6 * 60));
        assertEquals(7 * 60, b.tot);
        assertTrue(r.wijzig(() -> g.apps = new HashSet<>(Collections.singleton("a"))));
        assertEquals(2, g.apps.size());
        g.uitTot = 5;
        assertTrue(r.wijzig(() -> r.groepen.remove(g)));
        assertSame(g, r.groepen.get(0));
        assertTrue(r.wijzig(() -> r.extraKeerMax = 5));
        assertTrue("uitzetten zelf ook", r.wijzig(() -> r.traag = false));
        assertTrue(r.traag);
        morgen();
        assertEquals(6 * 60, b.tot);
        assertTrue(r.groepen.isEmpty());
        assertFalse(r.traag);
    }

    @Test public void programmaStoppenPasMorgen() {
        start(30);
        r.traag = true;
        assertTrue(r.wijzig(() -> p.zetDoel(60)));
        assertEquals(30, p.doel);
        assertFalse(r.wijzig(() -> p.zetDoel(15)));
        assertTrue(r.wijzig(p::stop));
        assertTrue(p.actief);
        morgen();
        assertFalse(p.actief);
    }

    @Test public void ochtendIsNietStraksAl() {
        java.time.ZoneId z = java.time.ZoneId.systemDefault();
        long laat = DAG.atTime(23, 50).atZone(z).toInstant().toEpochMilli(), vroeg = DAG.atTime(4, 0).atZone(z).toInstant().toEpochMilli();
        assertEquals(DAG.plusDays(1).atTime(5, 0).atZone(z).toInstant().toEpochMilli(), Regels.ochtend(laat));
        assertEquals(DAG.plusDays(1).atTime(5, 0).atZone(z).toInstant().toEpochMilli(), Regels.ochtend(vroeg));
    }

    @Test public void bewaartAlles() throws Exception {
        start(30);
        week(100);
        dag(40);
        p.antwoord(1, Tijd.nu());
        Regels k = new Regels();
        k.lees(new JSONObject(r.schrijf().toString()));
        assertEquals(r.schrijf().toString(), k.schrijf().toString());
        assertEquals(90, k.plan.limiet());
    }
}
