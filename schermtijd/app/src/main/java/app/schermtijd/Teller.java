package app.schermtijd;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Telt uit losse Android-gebeurtenissen hoe lang elke app per dag in beeld was. */
class Teller {
    // Zelfde waarden als UsageEvents.Event
    static final int OPEN = 1, PAUZE = 2, SCHERM_UIT = 16, GESTOPT = 23, UITZETTEN = 26, OPGESTART = 27;

    private final ZoneId zone;
    private LocalDate dag;
    private long dagStart, dagEinde, laatste;
    private Map<String, Long> totaal = new HashMap<>();
    /** Per app: de schermen die nu in beeld zijn, en sinds wanneer de app telt. */
    private final Map<String, Set<String>> schermen = new HashMap<>();
    private final Map<String, Long> sinds = new HashMap<>();
    /** Schermen met een pauze waarvan de bijbehorende "gestopt" nog moet komen. */
    private final Set<String> gepauzeerd = new HashSet<>();
    /** Afgesloten dagen, oudste eerst. */
    final List<Map<String, Long>> dagen = new ArrayList<>();

    Teller(LocalDate begin, ZoneId zone) {
        this.zone = zone;
        zetDag(begin);
        laatste = dagStart;
    }

    private void zetDag(LocalDate d) {
        dag = d;
        dagStart = d.atStartOfDay(zone).toInstant().toEpochMilli();
        dagEinde = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
    }

    /** Sluit dagen af tot en met het moment t. */
    void naar(long t) {
        while (t >= dagEinde) {
            for (Map.Entry<String, Long> e : sinds.entrySet()) {
                totaal.merge(e.getKey(), dagEinde - e.getValue(), Long::sum);
                e.setValue(dagEinde);
            }
            dagen.add(totaal);
            totaal = new HashMap<>();
            zetDag(dag.plusDays(1));
        }
    }

    void gebeurtenis(int type, String app, String scherm, long t) {
        // Na een harde uitval is het moment van uitgaan onbekend: tel tot het laatste teken van leven.
        if (type == OPGESTART) sluitAlles(laatste);
        naar(t);
        laatste = Math.max(laatste, t);
        String sleutel = app + "/" + scherm;
        switch (type) {
            case OPEN:
                schermen.computeIfAbsent(app, k -> new HashSet<>()).add(sleutel);
                sinds.putIfAbsent(app, t);
                break;
            case PAUZE:
                gepauzeerd.add(sleutel);
                sluit(app, sleutel, t);
                break;
            case GESTOPT:
                // Normaal hoort dit bij een eerdere pauze; zonder pauze is het scherm weggevallen.
                if (!gepauzeerd.remove(sleutel)) sluit(app, sleutel, t);
                break;
            case SCHERM_UIT:
            case UITZETTEN:
                sluitAlles(t);
                break;
        }
    }

    private void sluit(String app, String sleutel, long t) {
        Set<String> open = schermen.get(app);
        if (open == null) return;
        open.remove(sleutel);
        if (open.isEmpty()) {
            schermen.remove(app);
            Long s = sinds.remove(app);
            if (s != null) totaal.merge(app, Math.max(0, t - s), Long::sum);
        }
    }

    private void sluitAlles(long t) {
        for (Map.Entry<String, Long> e : sinds.entrySet())
            totaal.merge(e.getKey(), Math.max(0, t - e.getValue()), Long::sum);
        sinds.clear();
        schermen.clear();
        gepauzeerd.clear();
    }

    /** Alles behalve deze app is weg; vangnet voor als Android een sluiting niet meldt. */
    void alleen(String app, long t) {
        for (String a : new ArrayList<>(schermen.keySet()))
            if (!a.equals(app))
                for (String s : new ArrayList<>(schermen.get(a))) sluit(a, s, t);
    }

    Set<String> inBeeld() {
        return new HashSet<>(schermen.keySet());
    }

    /** Gebruik op de lopende dag. */
    Map<String, Long> vandaag(long nu) {
        Map<String, Long> uit = new HashMap<>(totaal);
        for (Map.Entry<String, Long> e : sinds.entrySet())
            uit.merge(e.getKey(), Math.max(0, nu - e.getValue()), Long::sum);
        return uit;
    }

    static LocalDate datum(long t, ZoneId zone) {
        return Instant.ofEpochMilli(t).atZone(zone).toLocalDate();
    }
}
