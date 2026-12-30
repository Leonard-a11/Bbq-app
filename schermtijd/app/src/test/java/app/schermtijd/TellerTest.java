package app.schermtijd;

import static org.junit.Assert.*;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

public class TellerTest {
    static final ZoneId Z = ZoneId.of("Europe/Amsterdam");
    static final long MIN = 60_000;
    final Teller t = new Teller(LocalDate.of(2026, 3, 2), Z);

    static long op(String s) { return LocalDateTime.parse(s).atZone(Z).toInstant().toEpochMilli(); }

    static final long BEGIN = op("2026-03-02T10:00");

    long gebruik(long nu) { return t.vandaag(nu).getOrDefault("a", 0L); }

    @Test public void teltOpenApp() {
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        assertEquals(5 * MIN, gebruik(BEGIN + 5 * MIN));
        t.gebeurtenis(Teller.PAUZE, "a", "X", BEGIN + 6 * MIN);
        assertEquals(6 * MIN, gebruik(BEGIN + 60 * MIN));
        assertTrue(t.inBeeld().isEmpty());
    }

    /** Nieuw scherm van dezelfde soort: de late "gestopt" van het oude mag het nieuwe niet sluiten. */
    @Test public void lateStopSluitNieuwSchermNiet() {
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        t.gebeurtenis(Teller.PAUZE, "a", "X", BEGIN + MIN);
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN + MIN);
        t.gebeurtenis(Teller.GESTOPT, "a", "X", BEGIN + MIN + 500);
        assertEquals(10 * MIN, gebruik(BEGIN + 10 * MIN));
    }

    @Test public void stopZonderPauzeEnSchermUit() {
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        t.gebeurtenis(Teller.GESTOPT, "a", "X", BEGIN + MIN);
        assertEquals(MIN, gebruik(BEGIN + 9 * MIN));
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN + 10 * MIN);
        t.gebeurtenis(Teller.SCHERM_UIT, "android", null, BEGIN + 12 * MIN);
        assertEquals(3 * MIN, gebruik(BEGIN + 60 * MIN));
    }

    @Test public void teltOpenenEnOntgrendelen() {
        t.gebeurtenis(Teller.ONTGRENDELD, "android", null, BEGIN);
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        t.gebeurtenis(Teller.PAUZE, "a", "X", BEGIN + 1);
        t.gebeurtenis(Teller.OPEN, "a", "Y", BEGIN + 2);
        t.gebeurtenis(Teller.PAUZE, "a", "Y", BEGIN + 3);
        t.gebeurtenis(Teller.OPEN, "b", "Z", BEGIN + 4);
        t.gebeurtenis(Teller.PAUZE, "b", "Z", BEGIN + 5);
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN + 6);
        t.rondAf(BEGIN + 7);
        assertEquals(2, (int) t.kerenPerDag.get(0).get("a"));
        assertEquals(1, (int) t.ontgrendeldPerDag.get(0));
    }

    @Test public void splitstOpMiddernacht() {
        t.gebeurtenis(Teller.OPEN, "a", "X", op("2026-03-02T23:50"));
        t.naar(op("2026-03-03T00:20"));
        assertEquals(10 * MIN, (long) t.dagen.get(0).get("a"));
        assertEquals(20 * MIN, gebruik(op("2026-03-03T00:20")));
    }

    @Test public void uitvalTeltNietMee() {
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        t.gebeurtenis(Teller.OPEN, "b", "Y", BEGIN + MIN);
        t.gebeurtenis(Teller.OPGESTART, "android", null, BEGIN + 300 * MIN);
        assertEquals(MIN, gebruik(BEGIN + 400 * MIN));
    }

    @Test public void startschermSluitDeRest() {
        t.gebeurtenis(Teller.OPEN, "a", "X", BEGIN);
        t.gebeurtenis(Teller.OPEN, "thuis", "H", BEGIN + MIN);
        t.alleen("thuis", BEGIN + MIN);
        assertEquals(MIN, gebruik(BEGIN + 9 * MIN));
    }
}
