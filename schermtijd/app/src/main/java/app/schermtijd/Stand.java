package app.schermtijd;

import android.content.Context;

import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Naam en stand van een app met een regel, voor melding en widget. */
class Stand {
    String id, naam;
    Regels.Status status;

    /** Alle apps met een regel, de app met de minste tijd over eerst. */
    static List<Stand> metRegel(Context c) {
        Regels r = Regels.van(c);
        Map<String, Long> gebruik = Meter.vandaag();
        long nu = Tijd.nu();
        List<Stand> l = new ArrayList<>();
        for (String id : r.appsMetRegel()) {
            Regels.Status st = r.status(id, gebruik.getOrDefault(id, 0L), nu, ZoneId.systemDefault());
            // Alleen een limiet op andere dagen: vandaag valt er niets te melden.
            if (st.over == Regels.Status.ONBEPERKT || !Apps.geinstalleerd(c, id)) continue;
            Stand s = new Stand();
            s.id = id;
            s.naam = Apps.naam(c, id);
            s.status = st;
            l.add(s);
        }
        l.sort((a, b) -> a.status.over != b.status.over
                ? Long.compare(a.status.over, b.status.over) : a.naam.compareToIgnoreCase(b.naam));
        return l;
    }
}
