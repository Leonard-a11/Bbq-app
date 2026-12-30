package app.schermtijd;

import java.time.Instant;
import java.time.ZoneId;

/** Tijden in gewone woorden. */
class Tijd {
    /** Alleen voor tests: verschuiving ten opzichte van de echte klok. */
    static long verschuiving;

    static long nu() { return System.currentTimeMillis() + verschuiving; }

    static java.time.LocalDate vandaag() { return Teller.datum(nu(), ZoneId.systemDefault()); }

    static String duur(long ms) {
        long min = ms / 60_000;
        if (min < 1) return ms < 1000 ? "0 min" : "< 1 min";
        if (min < 60) return min + " min";
        return min / 60 + " u" + (min % 60 > 0 ? " " + min % 60 + " min" : "");
    }

    /** Resterende tijd: naar boven afgerond, en de laatste minuut in seconden. */
    static String over(long ms) {
        if (ms < 60_000) return (ms + 999) / 1000 + " sec";
        return duur(ms + 59_999);
    }

    static String limiet(int min) {
        return min < 0 ? "Geen limiet" : min == 0 ? "Helemaal dicht" : duur(min * 60_000L);
    }

    static String klok(long t, ZoneId z) {
        java.time.LocalTime l = Instant.ofEpochMilli(t).atZone(z).toLocalTime();
        return Blok.klok(l.getHour() * 60 + l.getMinute());
    }

    /** "38 min van 45 min gebruikt", of zonder limiet "38 min vandaag". */
    static String gebruik(Regels.Status s) {
        if (s.limiet <= 0) return duur(s.gebruikt) + " vandaag";
        return duur(s.limietGebruikt) + " van " + duur(s.limiet) + (s.limietVan == null ? " gebruikt" : " voor " + s.limietVan);
    }

    /** Korte stand: "nog 25 min", "op", "dicht tot 07:00". */
    static String stand(Regels.Status s, ZoneId z) {
        if (s.geblokkeerd) return s.pauzeTot == Groep.TOT_AAN ? "uit" : s.dichtTot() > 0 ? "dicht tot " + klok(s.dichtTot(), z) : s.limiet == 0 ? "dicht" : "op";
        if (s.over == Regels.Status.ONBEPERKT) return "";
        // Zonder limiet zegt het aftellen tot een bloktijd uren van tevoren niets; noem dan de tijd.
        if (s.limiet < 0 && !s.extra && s.over > 3_600_000) return "open tot " + klok(s.straksVan, z);
        return "nog " + over(s.over);
    }
}
