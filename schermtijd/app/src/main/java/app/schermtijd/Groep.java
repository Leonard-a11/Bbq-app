package app.schermtijd;

import java.util.HashSet;
import java.util.Set;

/** Een categorie: apps die je in één keer uitzet of een time-out geeft. */
class Groep {
    static final long TOT_AAN = Long.MAX_VALUE;

    String naam = "";
    Set<String> apps = new HashSet<>();
    /** Dicht tot dit moment; 0 = open, TOT_AAN = tot je hem zelf weer aanzet. */
    long uitTot;

    boolean uit(long nu) { return uitTot > nu; }
}
