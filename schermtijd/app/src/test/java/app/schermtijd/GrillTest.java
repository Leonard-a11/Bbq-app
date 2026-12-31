package app.schermtijd;

import static org.junit.Assert.*;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.time.LocalDate;
import java.util.Collections;
import java.util.Set;

@RunWith(RobolectricTestRunner.class)
public class GrillTest {
    static final long MIN = 60_000, NU = 1_000_000_000L;
    static final LocalDate DAG = LocalDate.of(2026, 3, 4);
    static final Set<String> APPS = Collections.singleton("a");
    final Regels r = new Regels();
    final Grill g = r.grill;

    @Test public void kolenPerVijfMinutenEnStrengDubbel() {
        g.start("a", "A", NU, NU + 60 * MIN, false);
        assertTrue(g.verwerk(NU + 59 * MIN).isEmpty());
        assertEquals("🍗 Kippenpoot klaar! +12 kolen", g.verwerk(NU + 60 * MIN).get(0));
        g.start("a", "A", NU + 60 * MIN, NU + 90 * MIN, true);
        g.verwerk(NU + 90 * MIN);
        assertEquals(24, g.saldo);
        assertEquals(1, (int) g.goud.get("Hamburger"));
    }

    @Test public void tegelijkTeltMaarEenKeer() {
        for (String s : new String[]{"a", "b", "c"}) g.start(s, s, NU, NU + 30 * MIN, false);
        assertEquals(1, g.verwerk(NU + 30 * MIN).size());
        assertEquals(6, g.saldo);
        assertEquals(1, (int) g.klaar.get("Hamburger"));
    }

    @Test public void extraTijdLaatAanbranden() {
        Groep s = new Groep();
        s.naam = "Socials";
        s.apps.add("a");
        r.groepen.add(s);
        long nu = Tijd.nu();
        r.zetGroep(s, nu + 30 * MIN);
        assertTrue(r.geefExtra("a", nu + 1, Tijd.vandaag()));
        assertEquals(1, g.aangebrand);
        assertTrue(g.verwerk(nu + 31 * MIN).isEmpty());
        assertEquals("niet dubbel geteld", 1, g.aangebrand);
        assertEquals("dubbele opbrengst kwijt", -12, g.saldo);
    }

    @Test public void uitzettenZonderEindtijdIsGeenGerecht() {
        Groep s = new Groep();
        r.zetGroep(s, Groep.TOT_AAN);
        r.zetGroep(s, 0);
        assertEquals(0, g.opVuur.size() + g.aangebrand);
    }

    /** Week met elke dag zoveel minuten gebruik; de laatste is DAG + extra. */
    Teller week(int extra, int... min) {
        Teller t = new Teller(DAG.plusDays(extra - 6), TellerTest.Z);
        for (int i = 0; i < 7; i++) {
            long b = DAG.plusDays(extra - 6 + i).atTime(10, 0).atZone(TellerTest.Z).toInstant().toEpochMilli();
            t.gebeurtenis(Teller.OPEN, "a", "X", b);
            t.gebeurtenis(Teller.PAUZE, "a", "X", b + min[i] * MIN);
            if (i == 6) t.rondAf(b + 300 * MIN);
        }
        return t;
    }

    @Test public void dagdoelenEenKeerEnNietMetTerugwerkendeKracht() {
        r.zetLimiet("a", 60, 60);
        assertTrue(g.beoordeel(r, week(0, 10, 10, 10, 10, 10, 10, 10), APPS, DAG).isEmpty());
        assertFalse(g.moetBeoordelen(DAG));
        assertTrue(g.moetBeoordelen(DAG.plusDays(1)));
        // gisteren 20 min: binnen de limiet en onder het gemiddelde van 50
        assertEquals(2, g.beoordeel(r, week(1, 50, 50, 50, 50, 50, 20, 10), APPS, DAG.plusDays(1)).size());
        assertEquals(20, g.saldo);
        assertTrue(g.beoordeel(r, week(1, 50, 50, 50, 50, 50, 20, 10), APPS, DAG.plusDays(1)).isEmpty());
        // daarna een dag over de limiet: boete en de reeks begint opnieuw
        assertEquals("[Niet binnen je limieten gebleven. −10 kolen]", g.beoordeel(r, week(2, 50, 50, 50, 50, 20, 90, 10), APPS, DAG.plusDays(2)).toString());
        assertEquals(10, g.saldo);
        assertEquals(0, g.doelReeks);
    }

    @Test public void stoppenKostDubbelMaarEersteMinuutNiet() {
        g.saldo = g.verdiend = 155;
        g.start("a", "A", NU, NU + 60 * MIN, false);
        g.stop("a", NU + 30_000);
        assertEquals(155, g.saldo);
        assertEquals(0, g.aangebrand);
        g.hitte = 5;
        g.start("a", "A", NU, NU + 60 * MIN, false);
        g.stop("a", NU + 2 * MIN);
        assertEquals(131, g.saldo);
        assertEquals("rang kan zakken", 0, g.rang());
        assertEquals(0, g.hitte);
        for (int i = 0; i < 5; i++) {
            g.start("a", "A", NU, NU + 480 * MIN, false);
            g.stop("a", NU + 2 * MIN);
        }
        assertEquals("bodem", Grill.DIEPSTE, g.saldo);
        assertEquals(0, g.verdiend);
    }

    @Test public void hittereeksVerdubbelt() {
        long t = NU;
        for (int i = 0; i < 4; i++) {
            g.start("a", "A", t, t + 15 * MIN, false);
            g.verwerk(t += 15 * MIN);
        }
        assertEquals(3 + 3 + 3 + 6, g.saldo);
    }

    @Test public void uitdagingHalenOfVerliezen() {
        g.neemAan(1, NU);
        long t = NU;
        for (int i = 0; i < 3; i++) {
            g.start("a", "A", t, t + 120 * MIN, false);
            t += 120 * MIN;
            java.util.List<String> l = g.verwerk(t);
            assertEquals(i == 2, l.contains("Uitdaging Low & slow gehaald! +80 kolen"));
        }
        assertEquals(-1, g.uitdaging);
        assertEquals(3 * 24 + 80, g.saldo);
        g.neemAan(0, t);
        assertTrue(g.verwerk(t + 2 * 1440 * MIN).isEmpty());
        assertEquals("[Uitdaging Lunchrush niet gehaald. −20 kolen, Gezakt naar Grillhulp.]", g.verwerk(t + 3 * 1440 * MIN).toString());
        assertEquals(132, g.saldo);
    }

    @Test public void rangEnInwisselen() throws Exception {
        g.start("a", "A", NU, NU + 480 * MIN, true);
        assertEquals("Nieuwe rang: Worstenbakker!", g.verwerk(NU + 480 * MIN).get(1));
        Grill.Beloning b = new Grill.Beloning();
        b.naam = "Biefstuk";
        b.prijs = 150;
        g.beloningen.add(b);
        assertTrue(g.wisselIn(b));
        assertFalse(g.wisselIn(b));
        assertEquals("rang blijft na uitgeven", 1, g.rang());
        g.start("a", "A", NU, NU + MIN, false);
        Regels k = new Regels();
        k.lees(new JSONObject(r.schrijf().toString()));
        assertEquals(r.schrijf().toString(), k.schrijf().toString());
        assertEquals(42, k.grill.saldo);
    }
}
